package com.telephonedirectory.app.ui.settings

import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.telephonedirectory.app.data.ContactDao
import com.telephonedirectory.app.data.PhotoStore
import com.telephonedirectory.app.data.displayName
import com.telephonedirectory.app.domain.buildSections
import com.telephonedirectory.app.domain.writeCsv
import com.telephonedirectory.app.domain.writeVCards
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ExportFormat(val mimeType: String, val extension: String) {
    /** A contacts file with photos, for another phone, a backup, or this app again. */
    VCARD("text/x-vcard", "vcf"),

    /** A sheet for Excel or Google Sheets, without photos. */
    CSV("text/csv", "csv"),
    ;

    /** "Telephone Directory 2026-12-11.vcf" */
    fun suggestedName(now: Date = Date()): String =
        "Telephone Directory ${SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(now)}.$extension"
}

/** How the last export went, in words for the user. */
data class ExportResult(val message: String, val failed: Boolean = false)

/** What the About section shows. */
data class AppInfo(val versionName: String, val versionCode: Long, val installed: Long, val updated: Long) {
    companion object {
        fun of(context: Context): AppInfo {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= 33) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            return AppInfo(
                versionName = info.versionName ?: "?",
                versionCode = PackageInfoCompat.getLongVersionCode(info),
                installed = info.firstInstallTime,
                updated = info.lastUpdateTime,
            )
        }
    }
}

class SettingsViewModel(
    private val dao: ContactDao,
    private val photos: PhotoStore,
    private val resolver: ContentResolver,
    private val work: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    /** How many contacts are saved, or null until known. */
    val total: StateFlow<Int?> = dao.observeAll()
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The export being written, or null. */
    var exporting by mutableStateOf<ExportFormat?>(null)
        private set

    var result by mutableStateOf<ExportResult?>(null)
        private set

    /** Writes every contact, in directory order, to the file the user chose at [uri]. */
    fun export(uri: Uri, format: ExportFormat) {
        if (exporting != null) return
        exporting = format
        result = null
        viewModelScope.launch {
            result = try {
                val count = withContext(work) { write(uri, format) }
                val people = if (count == 1) "1 contact" else "$count contacts"
                val where = withContext(work) { resolver.displayName(uri) }?.let { " to $it" }.orEmpty()
                ExportResult("Saved $people$where.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Leave no half-written file behind.
                withContext(work) { runCatching { DocumentsContract.deleteDocument(resolver, uri) } }
                ExportResult("The file could not be saved. Please try again, or choose another place.", failed = true)
            }
            exporting = null
        }
    }

    private suspend fun write(uri: Uri, format: ExportFormat): Int {
        val contacts = buildSections(dao.observeAll().first()).flatMap { it.contacts }
        // "wt" empties a file that is being written over; not every provider knows it.
        val stream = runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: resolver.openOutputStream(uri)
            ?: throw IOException("Cannot write to $uri")
        stream.bufferedWriter(Charsets.UTF_8).use { out ->
            when (format) {
                ExportFormat.VCARD -> writeVCards(contacts, out) { c -> c.photo?.let(photos::bytesOf) }
                ExportFormat.CSV -> writeCsv(contacts, out)
            }
        }
        return contacts.size
    }
}
