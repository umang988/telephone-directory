package com.telephonedirectory.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.telephonedirectory.app.data.Contact
import com.telephonedirectory.app.data.ContactDao
import com.telephonedirectory.app.data.GitHubReleases
import com.telephonedirectory.app.data.installIntent
import com.telephonedirectory.app.data.PhotoStore
import com.telephonedirectory.app.ui.detail.ContactActions
import com.telephonedirectory.app.ui.detail.DeleteDialog
import com.telephonedirectory.app.ui.detail.DetailContent
import com.telephonedirectory.app.ui.detail.DetailViewModel
import com.telephonedirectory.app.ui.detail.place
import com.telephonedirectory.app.ui.edit.DiscardDialog
import com.telephonedirectory.app.ui.edit.EditContent
import com.telephonedirectory.app.ui.edit.EditViewModel
import com.telephonedirectory.app.ui.home.HomeContent
import com.telephonedirectory.app.ui.home.HomeViewModel
import com.telephonedirectory.app.ui.importer.ImportContent
import com.telephonedirectory.app.ui.importer.ImportStage
import com.telephonedirectory.app.ui.importer.ImportViewModel
import com.telephonedirectory.app.ui.settings.AppInfo
import com.telephonedirectory.app.ui.settings.ExportFormat
import com.telephonedirectory.app.ui.settings.SettingsContent
import com.telephonedirectory.app.ui.settings.SettingsViewModel
import com.telephonedirectory.app.ui.settings.UpdateViewModel

private const val HOME = "home"
private const val CONTACT = "contact/{id}"
private const val EDIT = "edit?id={id}"
private const val IMPORT = "import?uri={uri}"
private const val SETTINGS = "settings"
private const val NO_ID = -1L

private fun contactRoute(id: Long) = "contact/$id"
private fun editRoute(id: Long? = null) = "edit?id=${id ?: NO_ID}"
private fun importRoute(uri: Uri? = null) = if (uri == null) "import" else "import?uri=" + Uri.encode(uri.toString())

/** What the file picker offers: contact cards, spreadsheets saved as CSV, and files of unknown type. */
private val IMPORT_TYPES = arrayOf(
    "text/x-vcard", "text/vcard", "text/directory",
    "text/csv", "text/comma-separated-values", "application/csv", "application/vnd.ms-excel",
    "text/plain", "application/octet-stream",
)

/** [importUri] is a contacts file another app asked this one to open; the import screen opens on it. */
@Composable
fun DirectoryNavHost(
    dao: ContactDao,
    photos: PhotoStore,
    nav: NavHostController = rememberNavController(),
    importUri: Uri? = null,
) {
    NavHost(nav, startDestination = HOME) {
        composable(HOME) {
            val vm = viewModel { HomeViewModel(dao) }
            val state by vm.state.collectAsStateWithLifecycle()
            HomeContent(
                state = state,
                query = vm.query,
                onQueryChange = vm::onQueryChange,
                onOpen = { nav.navigate(contactRoute(it)) },
                onAdd = { nav.navigate(editRoute()) },
                onImport = { nav.navigate(importRoute()) },
                onSettings = { nav.navigate(SETTINGS) },
            )
        }

        composable(SETTINGS) {
            val context = LocalContext.current
            val vm = viewModel { SettingsViewModel(dao, photos, context.applicationContext.contentResolver) }
            val total by vm.total.collectAsStateWithLifecycle()
            val app = remember(context) { AppInfo.of(context) }
            val updates = viewModel {
                val releases = GitHubReleases(context.applicationContext.cacheDir, userAgent = "TelephoneDirectory/${app.versionName}")
                UpdateViewModel(releases, app.versionName)
            }
            // A downloaded update goes straight to Android's installer, which asks before replacing the app.
            val apk = updates.install
            LaunchedEffect(apk) {
                if (apk == null) return@LaunchedEffect
                try {
                    context.startActivity(installIntent(context, apk))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, "No app on this phone can install updates", Toast.LENGTH_SHORT).show()
                }
                updates.installerOpened()
            }
            // The system "save as" picker: the user chooses where the file goes; no storage permission needed.
            val saveVCard = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.VCARD.mimeType)) { uri ->
                if (uri != null) vm.export(uri, ExportFormat.VCARD)
            }
            val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.CSV.mimeType)) { uri ->
                if (uri != null) vm.export(uri, ExportFormat.CSV)
            }
            SettingsContent(
                app = app,
                total = total,
                exporting = vm.exporting,
                result = vm.result,
                onImport = { nav.navigate(importRoute()) },
                onExport = { format ->
                    val launcher = if (format == ExportFormat.VCARD) saveVCard else saveCsv
                    try {
                        launcher.launch(format.suggestedName())
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(context, "No file picker found on this phone", Toast.LENGTH_SHORT).show()
                    }
                },
                onBack = { nav.popBackStack() },
                update = updates.state,
                onUpdate = updates::onTap,
            )
        }

        composable(
            IMPORT,
            arguments = listOf(navArgument("uri") { type = NavType.StringType; nullable = true; defaultValue = null }),
        ) { entry ->
            val context = LocalContext.current
            val initial = entry.arguments?.getString("uri")?.let(Uri::parse)
            val vm = viewModel { ImportViewModel(dao, photos, context.applicationContext.contentResolver, initial) }
            // The system file picker: no storage permission needed.
            val chooseFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) vm.open(uri)
            }
            // Leaving halfway through saving would leave some photos copied in for nobody.
            BackHandler(enabled = vm.stage is ImportStage.Saving) {}
            ImportContent(
                stage = vm.stage,
                selected = vm.selected,
                problem = vm.problem,
                onChooseFile = { if (!vm.busy) chooseFile.launch(IMPORT_TYPES) },
                onToggle = vm::toggle,
                onSelectAll = vm::selectAll,
                onImport = {
                    vm.import { result ->
                        Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                        nav.popBackStack(HOME, inclusive = false)
                    }
                },
                onClose = { if (vm.stage !is ImportStage.Saving) nav.popBackStack() },
            )
        }

        composable(CONTACT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            val id = entry.arguments?.getLong("id") ?: NO_ID
            val vm = viewModel { DetailViewModel(dao, photos, id) }
            val state by vm.state.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val actions = remember(context) { IntentActions(context) }
            var confirmDelete by rememberSaveable { mutableStateOf(false) }
            val contact = state.contact

            // The contact vanished (deleted elsewhere): nothing to show here.
            LaunchedEffect(state) { if (state.loaded && contact == null) nav.popBackStack(HOME, inclusive = false) }

            if (contact != null) {
                DetailContent(
                    contact = contact,
                    actions = actions,
                    onBack = { nav.popBackStack() },
                    onEdit = { nav.navigate(editRoute(contact.id)) },
                    onDelete = { confirmDelete = true },
                )
                if (confirmDelete) {
                    DeleteDialog(
                        contact = contact,
                        onConfirm = {
                            confirmDelete = false
                            vm.delete(contact) { nav.popBackStack(HOME, inclusive = false) }
                        },
                        onDismiss = { confirmDelete = false },
                    )
                }
            }
        }

        composable(
            EDIT,
            arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = NO_ID }),
        ) { entry ->
            val id = entry.arguments?.getLong("id")?.takeIf { it != NO_ID }
            val vm = viewModel { EditViewModel(dao, photos, id) }
            var confirmDiscard by rememberSaveable { mutableStateOf(false) }
            // The system photo picker: no storage permission needed.
            val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                if (uri != null) vm.pickedPhoto(uri)
            }
            val close: () -> Unit = {
                if (vm.hasChanges) confirmDiscard = true else nav.popBackStack()
            }

            BackHandler(enabled = vm.hasChanges) { confirmDiscard = true }

            if (vm.loaded) {
                EditContent(
                    isNew = vm.isNew,
                    form = vm.form,
                    errors = vm.errors,
                    onChange = vm::change,
                    onSave = {
                        vm.save { savedId ->
                            if (id == null) {
                                // A new contact opens on its own page.
                                nav.navigate(contactRoute(savedId)) { popUpTo(HOME) }
                            } else {
                                nav.popBackStack()
                            }
                        }
                    },
                    onClose = { close() },
                    photoBusy = vm.photoBusy,
                    photoProblem = vm.photoProblem,
                    onPickPhoto = {
                        pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onRemovePhoto = vm::removePhoto,
                    otherMobileErrors = vm.otherMobileErrors,
                    onChangeOtherMobile = vm::changeOtherMobile,
                    onAddMobile = vm::addMobile,
                    onRemoveMobile = vm::removeMobile,
                )
            }
            if (confirmDiscard) {
                DiscardDialog(
                    onDiscard = {
                        confirmDiscard = false
                        nav.popBackStack()
                    },
                    onKeepEditing = { confirmDiscard = false },
                )
            }
        }
    }

    LaunchedEffect(importUri) {
        if (importUri != null) nav.navigate(importRoute(importUri))
    }
}

/** Hands a contact's number, e-mail or address to the phone's own apps. */
private class IntentActions(private val context: Context) : ContactActions {
    override fun call(number: String) =
        launch(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)), "phone")

    override fun message(number: String) =
        launch(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)), "messaging")

    override fun email(contact: Contact) {
        if (contact.email.isBlank()) return
        launch(Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", contact.email, null)), "e-mail")
    }

    override fun map(contact: Contact) {
        val place = contact.place()
        if (place.isBlank()) return
        launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(place))), "maps")
    }

    private fun launch(intent: Intent, what: String) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No $what app found on this phone", Toast.LENGTH_SHORT).show()
        }
    }
}
