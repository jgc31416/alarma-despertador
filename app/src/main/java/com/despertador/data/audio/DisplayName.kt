package com.despertador.data.audio

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns

/**
 * The file name the user saw in the picker, or null if the provider does not give one.
 * `uri.lastPathSegment` is no substitute: it is a document ID such as "msf:1000012345".
 */
fun ContentResolver.queryDisplayName(uri: Uri): String? = runCatching {
    query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
}.getOrNull()
