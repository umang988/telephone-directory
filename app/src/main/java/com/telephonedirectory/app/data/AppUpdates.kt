package com.telephonedirectory.app.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** A version of the app published on GitHub, with the APK that installs it. */
data class Release(
    /** "1.4", from the tag "v1.4". */
    val version: String,
    val apkUrl: String,
    /** In bytes, or 0 when GitHub does not say. */
    val apkSize: Long,
    /** What changed, as written on the release page. */
    val notes: String = "",
)

/** The newest release of the app's GitHub repository. Drafts and pre-releases are never "latest". */
const val LATEST_RELEASE_URL = "https://api.github.com/repos/umang988/telephone-directory/releases/latest"

/** Folder in the app's cache that downloaded APKs go to; res/xml/update_paths.xml shares it with the installer. */
private const val UPDATE_DIR = "updates"

/** The release in GitHub's release JSON, or null when it has no version tag or no APK attached. */
fun parseRelease(json: String): Release? {
    val release = JSONObject(json)
    val version = release.text("tag_name").removePrefix("v").removePrefix("V")
    if (version.none(Char::isDigit)) return null
    val assets = release.optJSONArray("assets") ?: return null
    val apk = (0 until assets.length())
        .map(assets::getJSONObject)
        .firstOrNull { it.text("name").endsWith(".apk", ignoreCase = true) }
        ?: return null
    val url = apk.text("browser_download_url")
    if (!url.startsWith("https://")) return null
    return Release(version, url, apk.optLong("size"), release.text("body").replace("\r", ""))
}

/** The string at [key], or "" when it is missing or null (optString would give "null"). */
private fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key).trim()

/** Whether version [candidate] ("1.10") comes after [current] ("1.9"). Parts compare as numbers; a missing part is 0. */
fun isNewer(candidate: String, current: String): Boolean {
    val a = versionParts(candidate)
    val b = versionParts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}

private fun versionParts(version: String): List<Int> =
    version.trim().removePrefix("v").split('.').map { part -> part.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }

/** Where new versions of the app come from. */
interface Releases {
    /** The newest published release, or null when nothing with an APK is published. Throws when it cannot be reached. */
    suspend fun latest(): Release?

    /** Fetches the APK of [release] and returns the file. [onProgress] gets 0..1 when the size is known. */
    suspend fun download(release: Release, onProgress: (Float) -> Unit): File

    /** Deletes a downloaded APK that is no longer needed. */
    suspend fun clear() {}
}

/** Releases published on GitHub, downloaded into [cacheDir]. */
class GitHubReleases(
    private val cacheDir: File,
    /** GitHub refuses requests without one. */
    private val userAgent: String,
    private val latestUrl: String = LATEST_RELEASE_URL,
    private val work: CoroutineDispatcher = Dispatchers.IO,
) : Releases {
    private val dir get() = File(cacheDir, UPDATE_DIR)

    override suspend fun latest(): Release? = withContext(work) {
        val connection = open(latestUrl)
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_OK -> parseRelease(connection.inputStream.bufferedReader().use { it.readText() })
                // Nothing published yet.
                HttpURLConnection.HTTP_NOT_FOUND -> null
                else -> throw IOException("GitHub answered $code")
            }
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun download(release: Release, onProgress: (Float) -> Unit): File = withContext(work) {
        val dir = dir.apply { deleteRecursively(); mkdirs() }
        val apk = File(dir, "telephone-directory-${release.version}.apk")
        val partial = File(dir, "${apk.name}.part")
        // GitHub sends the file from another host; HttpURLConnection follows https-to-https redirects.
        val connection = open(release.apkUrl)
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("The download answered $code")
            // The size GitHub lists for the file is what must arrive; the server's own length is the fallback.
            val total = release.apkSize.takeIf { it > 0 } ?: connection.contentLengthLong
            var done = 0L
            connection.inputStream.use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        done += n
                        if (total > 0) onProgress((done.toFloat() / total).coerceAtMost(1f))
                    }
                }
            }
            // A cut-off download is not an APK the installer can read.
            if (total > 0 && done != total) throw IOException("Got $done of $total bytes")
            if (!partial.renameTo(apk)) throw IOException("Cannot keep the download")
            apk
        } catch (e: Throwable) {
            partial.delete()
            throw e
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun clear() {
        withContext(work) { dir.deleteRecursively() }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", userAgent)
    }
}

/**
 * Opens Android's own installer on a downloaded [apk]. It asks before updating, and the first time it asks
 * the user to allow installs from this app. Contacts and photos are kept: only the app is replaced.
 */
fun installIntent(context: Context, apk: File): Intent {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
    return Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
}
