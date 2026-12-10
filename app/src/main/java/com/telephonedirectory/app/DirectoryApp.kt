package com.telephonedirectory.app

import android.app.Application
import com.telephonedirectory.app.data.ContactDatabase
import com.telephonedirectory.app.data.PhotoStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

class DirectoryApp : Application() {
    val database: ContactDatabase by lazy { ContactDatabase.create(this) }
    val photos: PhotoStore by lazy { PhotoStore(File(filesDir, "photos"), contentResolver) }

    override fun onCreate() {
        super.onCreate()
        val startedAt = System.currentTimeMillis()
        // A photo picked for an edit that was never saved (the app was closed mid-edit) belongs to nobody.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            photos.sweep(keep = database.contacts().photoNames().toSet(), olderThan = startedAt)
        }
    }
}
