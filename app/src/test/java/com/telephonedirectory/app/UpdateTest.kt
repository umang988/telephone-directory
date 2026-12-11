package com.telephonedirectory.app

import com.telephonedirectory.app.data.GitHubReleases
import com.telephonedirectory.app.data.Release
import com.telephonedirectory.app.data.Releases
import com.telephonedirectory.app.data.isNewer
import com.telephonedirectory.app.data.parseRelease
import com.telephonedirectory.app.ui.settings.UpdateState
import com.telephonedirectory.app.ui.settings.UpdateViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** Finding a newer version on GitHub, downloading it, and what Settings shows on the way. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UpdateTest {
    @get:Rule val tmp = TemporaryFolder()

    /** Trimmed from a real api.github.com/repos/…/releases/latest answer. */
    private fun releaseJson(tag: String = "v1.4", assetName: String = "telephone-directory-1.4.apk", body: String? = "\"- Update from Settings\\r\\n- Photo tap\"") = """
        {
          "tag_name": "$tag",
          "name": "Telephone & Address Directory 1.4",
          "draft": false,
          "prerelease": false,
          "body": $body,
          "assets": [
            {"name": "checksums.txt", "size": 80, "browser_download_url": "https://github.com/umang988/telephone-directory/releases/download/$tag/checksums.txt"},
            {"name": "$assetName", "size": 1682696, "content_type": "application/vnd.android.package-archive",
             "browser_download_url": "https://github.com/umang988/telephone-directory/releases/download/$tag/$assetName"}
          ]
        }
    """.trimIndent()

    @Test fun readsTheApkOfTheLatestRelease() {
        val release = parseRelease(releaseJson())!!
        assertEquals("1.4", release.version)
        assertEquals("https://github.com/umang988/telephone-directory/releases/download/v1.4/telephone-directory-1.4.apk", release.apkUrl)
        assertEquals(1682696L, release.apkSize)
        assertEquals("- Update from Settings\n- Photo tap", release.notes)
    }

    @Test fun releaseWithoutNotesOrApk() {
        assertEquals("", parseRelease(releaseJson(body = "null"))!!.notes)
        assertNull("no APK attached", parseRelease(releaseJson(assetName = "source.zip")))
        assertNull("not a version tag", parseRelease(releaseJson(tag = "latest")))
    }

    @Test fun comparesVersionsAsNumbers() {
        assertTrue(isNewer("1.4", "1.3"))
        assertTrue(isNewer("1.10", "1.9"))
        assertTrue(isNewer("1.3.1", "1.3"))
        assertTrue(isNewer("2.0", "1.12.4"))
        assertFalse(isNewer("1.3", "1.3"))
        assertFalse(isNewer("1.3.0", "1.3"))
        assertFalse(isNewer("1.2", "1.3"))
        assertFalse(isNewer("v1.3", "1.3"))
    }

    private val v15 = Release("1.5", "https://example.invalid/telephone-directory-1.5.apk", 1_700_000)

    private class FakeReleases(var latest: Release?, var fail: Boolean = false) : Releases {
        var downloads = 0
        var cleared = false
        override suspend fun latest(): Release? = if (fail) throw IOException("offline") else latest
        override suspend fun download(release: Release, onProgress: (Float) -> Unit): File {
            downloads++
            if (fail) throw IOException("offline")
            onProgress(0.5f)
            return File("telephone-directory-${release.version}.apk")
        }
        override suspend fun clear() {
            cleared = true
        }
    }

    @Test fun offersANewerVersionAndHandsItToTheInstaller() {
        val releases = FakeReleases(v15)
        val vm = UpdateViewModel(releases, currentVersion = "1.4")
        assertEquals(UpdateState.Available(v15), vm.state)
        assertNull("nothing to install before the tap", vm.install)

        vm.onTap()
        val apk = File("telephone-directory-1.5.apk")
        assertEquals(UpdateState.Downloaded(v15, apk), vm.state)
        assertEquals(apk, vm.install)
        vm.installerOpened()
        assertNull(vm.install)

        // The installer was closed by mistake: tapping again reopens it without downloading again.
        vm.onTap()
        assertEquals(apk, vm.install)
        assertEquals(1, releases.downloads)
    }

    @Test fun sameOrOlderVersionIsUpToDate() {
        val releases = FakeReleases(Release("1.4", v15.apkUrl, 0))
        val vm = UpdateViewModel(releases, currentVersion = "1.4")
        assertEquals(UpdateState.UpToDate, vm.state)
        assertTrue("the APK of an update already installed is deleted", releases.cleared)

        assertEquals(UpdateState.UpToDate, UpdateViewModel(FakeReleases(latest = null), "1.4").state)
    }

    @Test fun offlineCheckAndDownloadCanBeTriedAgain() {
        val releases = FakeReleases(v15, fail = true)
        val vm = UpdateViewModel(releases, currentVersion = "1.4")
        val failed = vm.state as UpdateState.Failed
        assertNull(failed.release)
        assertTrue(failed.message.startsWith("Could not reach GitHub"))

        releases.fail = false
        vm.onTap()
        assertEquals(UpdateState.Available(v15), vm.state)

        releases.fail = true
        vm.onTap()
        assertEquals("a failed download keeps the release, so the next tap downloads", v15, (vm.state as UpdateState.Failed).release)
        releases.fail = false
        vm.onTap()
        assertTrue(vm.state is UpdateState.Downloaded)
    }

    private var server: ServerSocket? = null

    @After fun stopServer() {
        server?.close()
    }

    /** A local stand-in for GitHub: [routes] maps a path to its status and body. Returns the base URL. */
    private fun serve(vararg routes: Pair<String, Pair<Int, ByteArray>>): String {
        val socket = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        server = socket
        thread(isDaemon = true) {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                client.use {
                    val request = client.getInputStream().bufferedReader()
                    val path = request.readLine().orEmpty().split(' ').getOrElse(1) { "/" }
                    // Read the headers too: closing with them unread can reset the connection before the answer arrives.
                    while (!request.readLine().isNullOrEmpty()) Unit
                    val (code, body) = routes.toMap()[path] ?: (404 to ByteArray(0))
                    val out = client.getOutputStream()
                    out.write("HTTP/1.1 $code X\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    out.write(body)
                    out.flush()
                }
            }
        }
        return "http://127.0.0.1:${socket.localPort}"
    }

    @Test fun downloadsTheApkIntoTheCache() = runBlocking {
        val apkBytes = ByteArray(200_000) { (it % 251).toByte() }
        val base = serve(
            "/latest" to (200 to releaseJson().toByteArray()),
            "/apk" to (200 to apkBytes),
        )
        val cache = tmp.newFolder("cache")
        val releases = GitHubReleases(cache, "test", latestUrl = "$base/latest", work = Dispatchers.Unconfined)
        assertEquals("1.4", releases.latest()!!.version)

        val progress = mutableListOf<Float>()
        val apk = releases.download(Release("1.4", "$base/apk", apkBytes.size.toLong())) { progress += it }
        assertArrayEquals(apkBytes, apk.readBytes())
        assertEquals(File(cache, "updates/telephone-directory-1.4.apk"), apk)
        assertEquals(1f, progress.last())
        assertEquals("no half-finished file is left", listOf(apk.name), apk.parentFile!!.list()!!.toList())

        releases.clear()
        assertFalse(apk.exists())
    }

    @Test fun nothingPublishedAndBrokenDownloads() = runBlocking {
        val base = serve("/missing" to (404 to ByteArray(0)), "/short" to (200 to ByteArray(1000)))
        val cache = tmp.newFolder("cache")
        assertNull(GitHubReleases(cache, "test", latestUrl = "$base/missing", work = Dispatchers.Unconfined).latest())

        val releases = GitHubReleases(cache, "test", work = Dispatchers.Unconfined)
        try {
            // GitHub said 5000 bytes but only 1000 came.
            releases.download(Release("1.4", "$base/short", 5000)) {}
            fail("a cut-off download is not kept")
        } catch (_: IOException) {
        }
        assertEquals(emptyList<String>(), File(cache, "updates").list()!!.toList())
    }
}
