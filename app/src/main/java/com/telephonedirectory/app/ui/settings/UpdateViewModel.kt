package com.telephonedirectory.app.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.telephonedirectory.app.data.Release
import com.telephonedirectory.app.data.Releases
import com.telephonedirectory.app.data.isNewer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

/** Where looking for, and fetching, a new version of the app has got to. */
sealed interface UpdateState {
    data object Checking : UpdateState

    /** This is the newest version, or nothing is published yet. */
    data object UpToDate : UpdateState

    data class Available(val release: Release) : UpdateState

    /** [progress] runs from 0 to 1, or is null until the size is known. */
    data class Downloading(val release: Release, val progress: Float?) : UpdateState

    /** Fetched and handed to Android's installer. */
    data class Downloaded(val release: Release, val apk: File) : UpdateState

    /** [release] is set when the check worked but the download did not, so trying again downloads. */
    data class Failed(val message: String, val release: Release? = null) : UpdateState
}

/** Looks for a newer version as soon as it is made, and fetches it when the user taps Update now. */
class UpdateViewModel(private val releases: Releases, private val currentVersion: String) : ViewModel() {
    var state by mutableStateOf<UpdateState>(UpdateState.Checking)
        private set

    /** A downloaded APK for the screen to hand to the installer, which then calls [installerOpened]. */
    var install by mutableStateOf<File?>(null)
        private set

    private var job: Job? = null

    init {
        check()
    }

    /** Tapping the update row: check again, download, or reopen the installer. */
    fun onTap() {
        when (val now = state) {
            UpdateState.UpToDate -> check()
            is UpdateState.Available -> download(now.release)
            is UpdateState.Downloaded -> install = now.apk
            is UpdateState.Failed -> if (now.release != null) download(now.release) else check()
            UpdateState.Checking, is UpdateState.Downloading -> Unit
        }
    }

    fun installerOpened() {
        install = null
    }

    private fun check() {
        if (job?.isActive == true) return
        state = UpdateState.Checking
        job = viewModelScope.launch {
            state = try {
                val latest = releases.latest()
                if (latest != null && isNewer(latest.version, currentVersion)) {
                    UpdateState.Available(latest)
                } else {
                    // The APK an earlier update was installed from.
                    releases.clear()
                    UpdateState.UpToDate
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateState.Failed("Could not reach GitHub to look for updates. Check the internet connection, then tap to try again.")
            }
        }
    }

    private fun download(release: Release) {
        if (job?.isActive == true) return
        state = UpdateState.Downloading(release, null)
        job = viewModelScope.launch {
            state = try {
                val apk = releases.download(release) { progress -> state = UpdateState.Downloading(release, progress) }
                install = apk
                UpdateState.Downloaded(release, apk)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateState.Failed("The download did not finish. Check the internet connection, then tap to try again.", release)
            }
        }
    }
}
