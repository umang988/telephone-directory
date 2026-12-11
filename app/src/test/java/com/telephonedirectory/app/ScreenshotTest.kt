package com.telephonedirectory.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ApplicationProvider
import com.telephonedirectory.app.data.Contact
import com.telephonedirectory.app.data.PhotoStore
import com.telephonedirectory.app.data.Release
import com.telephonedirectory.app.domain.ContactForm
import com.telephonedirectory.app.domain.Field
import com.telephonedirectory.app.domain.ImportedContact
import com.telephonedirectory.app.domain.otherMobileProblems
import com.telephonedirectory.app.domain.reviewImport
import com.telephonedirectory.app.domain.buildSections
import com.telephonedirectory.app.domain.search
import com.telephonedirectory.app.domain.validate
import com.telephonedirectory.app.ui.components.LocalPhotos
import com.telephonedirectory.app.ui.detail.ContactActions
import com.telephonedirectory.app.ui.detail.DetailContent
import com.telephonedirectory.app.ui.edit.EditContent
import com.telephonedirectory.app.ui.edit.toForm
import com.telephonedirectory.app.ui.edit.with
import com.telephonedirectory.app.ui.home.HomeContent
import com.telephonedirectory.app.ui.home.HomeState
import com.telephonedirectory.app.ui.importer.ImportContent
import com.telephonedirectory.app.ui.importer.ImportStage
import com.telephonedirectory.app.ui.settings.AppInfo
import com.telephonedirectory.app.ui.settings.ExportResult
import com.telephonedirectory.app.ui.settings.SettingsContent
import com.telephonedirectory.app.ui.settings.UpdateState
import com.telephonedirectory.app.ui.theme.DirectoryTheme
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.GregorianCalendar
import java.util.Locale

/** Renders each screen to build/screenshots so the design can be reviewed without a device. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi", application = Application::class)
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var id = 0L
    private fun c(name: String, surname: String, mobile: String, email: String = "", address: String = "", city: String = "") =
        Contact(++id, name, surname, mobile, email, address, city)

    private val people = listOf(
        c("Samantha", "Smith", "+91 98765 43210", "samantha@email.com", "Street 45678, Navrangpura", "Ahmedabad")
            .copy(nickname = "Sam", role = "Doctor", photo = "samantha.jpg"),
        c("Aarav", "Patel", "98250 11223", city = "Surat").copy(photo = "samantha.jpg"),
        c("Ananya", "Iyer", "+91 99887 76655"),
        c("Bhavesh", "Shah", "97277 44556", city = "Vadodara"),
        c("Chirag", "Desai", "98980 12345"),
        c("Dhruvi", "Mehta", "90990 67890", city = "Rajkot"),
        c("Hetal", "Joshi", "94260 11122"),
        c("Kiran", "Trivedi", "98245 33344"),
        c("Mansi", "Parekh", "99099 55566"),
        c("Nirav", "Bhatt", "97123 77788"),
        c("Pooja", "Raval", "93270 99900"),
        c("Ravi", "Kumar", "98240 22233"),
    )

    /** A photo store holding one stand-in portrait, read on the calling thread so it is ready for the frame. */
    private val photos: PhotoStore by lazy {
        val dir = File("build/test-photos").apply { mkdirs() }
        File(dir, "samantha.jpg").outputStream().use { portrait().compress(Bitmap.CompressFormat.JPEG, 90, it) }
        PhotoStore(dir, ApplicationProvider.getApplicationContext<Context>().contentResolver, Dispatchers.Unconfined)
    }

    /** Head and shoulders on a soft background. */
    private fun portrait(): Bitmap {
        val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 512f, 512f, 0xFFB4CDEB.toInt(), 0xFFF9E3C3.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, 512f, 512f, paint)
        paint.shader = null
        paint.color = 0xFF5B3A32.toInt()
        canvas.drawCircle(256f, 200f, 118f, paint)
        paint.color = 0xFFE3B08E.toInt()
        canvas.drawOval(176f, 140f, 336f, 330f, paint)
        paint.color = 0xFFEC959A.toInt()
        canvas.drawOval(86f, 350f, 426f, 720f, paint)
        return bitmap
    }

    private val noActions = object : ContactActions {
        override fun call(number: String) = Unit
        override fun message(number: String) = Unit
        override fun email(contact: Contact) = Unit
        override fun map(contact: Contact) = Unit
    }

    /** Renders [content], runs [act] (a tap or scroll) once it is on screen, then saves the picture. */
    private fun snap(name: String, act: () -> Unit = {}, content: @Composable () -> Unit) {
        Locale.setDefault(Locale.ENGLISH)
        val store = photos
        rule.setContent { DirectoryTheme { CompositionLocalProvider(LocalPhotos provides store) { content() } } }
        rule.mainClock.advanceTimeBy(800)
        rule.waitForIdle()
        act()
        rule.mainClock.advanceTimeBy(800)
        rule.waitForIdle()
        // Draw the window in software: captureToImage waits for a hardware frame Robolectric never produces.
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun home(list: List<Contact>, query: String = "") =
        HomeState(loaded = true, total = list.size, sections = buildSections(search(list, query)))

    @Test fun home() = snap("01_home") {
        HomeContent(home(people), "", {}, {}, {})
    }

    @Test @Config(qualifiers = "w360dp-h760dp-xhdpi")
    fun homeNarrow() = snap("09_home_narrow") {
        val more = people + c("Bhagyashree", "Venkataraman", "+91 98765 43210 ")
        HomeContent(home(more), "", {}, {}, {})
    }

    @Test fun homeSearch() = snap("02_home_search") {
        HomeContent(home(people, "ah"), "ah", {}, {}, {})
    }

    @Test fun homeEmpty() = snap("03_home_empty") {
        HomeContent(home(emptyList()), "", {}, {}, {})
    }

    @Test fun homeNoResults() = snap("04_home_no_results") {
        HomeContent(home(people, "zzz"), "zzz", {}, {}, {})
    }

    /** Tapping a tab opens its letter, and it stays open even though K cannot scroll to the top. */
    @Test fun homeTabTapped() = snap("12_home_tab_k", act = { rule.onNodeWithContentDescription("Letter K").performClick() }) {
        HomeContent(home(people), "", {}, {}, {})
    }

    /** Scrolling moves the open tab along with the list. */
    @Test fun homeScrolled() = snap("13_home_scrolled_d", act = { rule.onNode(hasScrollAction()).performScrollToIndex(7) }) {
        HomeContent(home(people), "", {}, {}, {})
    }

    @Test @Config(qualifiers = "w400dp-h1100dp-xhdpi")
    fun detail() = snap("05_detail") {
        DetailContent(people.first(), noActions, {}, {}, {})
    }

    @Test fun detailSparse() = snap("06_detail_sparse") {
        DetailContent(people[2], noActions, {}, {}, {})
    }

    @Test @Config(qualifiers = "w400dp-h1100dp-xhdpi")
    fun editNew() = snap("07_add") {
        var form by remember { mutableStateOf(ContactForm()) }
        EditContent(true, form, emptyMap(), { f, v -> form = form.with(f, v) }, {}, {})
    }

    @Test fun editErrors() = snap("08_edit_errors") {
        val form = people.first().toForm().copy(mobile = "98765", email = "samantha@", name = "")
        EditContent(false, form, validate(form), { _: Field, _: String -> }, {}, {})
    }

    @Test fun editPhotoProblem() = snap("10_edit_photo_problem") {
        val form = people[2].toForm().copy(role = "milkman")
        EditContent(
            false, form, emptyMap(), { _: Field, _: String -> }, {}, {},
            photoProblem = "That picture could not be opened. Try another one.",
        )
    }

    @Test @Config(qualifiers = "w360dp-h760dp-xhdpi")
    fun detailNarrowLongName() = snap("11_detail_narrow") {
        val long = c("Bhagyashree", "Venkataraman", "+91 98765 43210").copy(nickname = "Bhagya", role = "Electrician")
        DetailContent(long, noActions, {}, {}, {})
    }

    @Test fun importStart() = snap("14_import_start") {
        ImportContent(ImportStage.Start, emptySet(), {}, {}, {}, {}, {})
    }

    @Test fun importReview() = snap("15_import_review") {
        fun person(name: String, surname: String, mobile: String, role: String = "", photo: ByteArray? = null) =
            ImportedContact(ContactForm(name = name, surname = surname, mobile = mobile, role = role), photo)
        val jpeg = ByteArrayOutputStream().also { portrait().compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        val read = listOf(
            person("Ramesh", "Bharwad", "98250 44556", role = "Milkman"),
            person("Sunita", "Desai", "+91 99099 12121", photo = jpeg),
            person("Samantha", "Smith", "098765 43210"),
            person("Vijay", "Solanki", "97277 80808", role = "Electrician"),
            person("Office", "", ""),
            person("Gita", "", "99251 33221", role = "Maid"),
            // Already saved, with a second number the directory does not have yet.
            ImportedContact(ContactForm(name = "Ananya", surname = "Iyer", mobile = "99887 76655", otherMobiles = listOf("97271 12345"))),
        )
        val review = ImportStage.Review("contacts.vcf", reviewImport(read, people))
        ImportContent(review, review.suggested, {}, {}, {}, {}, {})
    }

    @Test @Config(qualifiers = "w400dp-h1100dp-xhdpi")
    fun detailSeveralNumbers() = snap("18_detail_numbers") {
        DetailContent(people.first().copy(otherMobiles = listOf("079 2630 1234", "98250 99887")), noActions, {}, {}, {})
    }

    @Test @Config(qualifiers = "w400dp-h1100dp-xhdpi")
    fun editSeveralNumbers() = snap("19_edit_numbers") {
        val form = people.first().toForm().copy(otherMobiles = listOf("079 2630 1234", "98250"))
        EditContent(
            false, form, emptyMap(), { _: Field, _: String -> }, {}, {},
            otherMobileErrors = otherMobileProblems(form),
        )
    }

    private val appInfo = AppInfo(
        versionName = "1.2",
        versionCode = 3,
        installed = GregorianCalendar(2026, 11, 1).timeInMillis,
        updated = GregorianCalendar(2026, 11, 11).timeInMillis,
    )

    @Test @Config(qualifiers = "w400dp-h1000dp-xhdpi")
    fun settings() = snap("16_settings") {
        val result = ExportResult("Saved 12 contacts to Telephone Directory 2026-12-11.vcf.")
        SettingsContent(appInfo, people.size, exporting = null, result = result, {}, {}, {}, update = UpdateState.UpToDate)
    }

    @Test fun settingsEmptyWhileStarting() = snap("17_settings_empty") {
        SettingsContent(appInfo.copy(updated = appInfo.installed), 0, exporting = null, result = null, {}, {}, {}, update = UpdateState.Checking)
    }

    @Test fun settingsUpdateAvailable() = snap("20_settings_update") {
        val notes = "- Tap the round photo in the form to pick a picture.\n- Empty fields no longer show example text.\n" +
            "- Settings → App updates finds and installs new versions."
        val release = Release("1.5", "https://example.invalid/telephone-directory-1.5.apk", 1_700_000, notes)
        SettingsContent(appInfo, people.size, exporting = null, result = null, {}, {}, {}, update = UpdateState.Available(release))
    }

    @Test fun settingsUpdateFailed() = snap("21_settings_update_failed") {
        val failed = UpdateState.Failed("Could not reach GitHub to look for updates. Check the internet connection, then tap to try again.")
        SettingsContent(appInfo, people.size, exporting = null, result = null, {}, {}, {}, update = failed)
    }
}
