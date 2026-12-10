package com.telephonedirectory.app

import android.content.ContentResolver
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.content.IntentCompat
import com.telephonedirectory.app.ui.DirectoryNavHost
import com.telephonedirectory.app.ui.components.LocalPhotos
import com.telephonedirectory.app.ui.theme.DirectoryTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The pages are always light paper, so keep dark status and navigation bar icons.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val app = application as DirectoryApp
        // Only on a fresh start: after a rotation the import screen is already open.
        val shared = if (savedInstanceState == null) contactsFileIn(intent) else null
        setContent {
            DirectoryTheme {
                CompositionLocalProvider(LocalPhotos provides app.photos) {
                    DirectoryNavHost(app.database.contacts(), app.photos, importUri = shared)
                }
            }
        }
    }
}

/** A contacts file another app asked this one to open (a .vcf from a chat or a file manager), or null. */
private fun contactsFileIn(intent: Intent?): Uri? {
    val uri = when (intent?.action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        else -> null
    }
    // Only a file another app hands over, never a file:// path that could point into this app's own storage.
    return uri?.takeIf { it.scheme == ContentResolver.SCHEME_CONTENT }
}
