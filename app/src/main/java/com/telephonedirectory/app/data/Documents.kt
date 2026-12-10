package com.telephonedirectory.app.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns

/** The name a file picker shows for [uri], such as "contacts.vcf", or null when there is none. */
fun ContentResolver.displayName(uri: Uri): String? {
    val name = try {
        query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (e: Exception) {
        null
    }
    return name ?: uri.lastPathSegment?.substringAfterLast('/')
}
