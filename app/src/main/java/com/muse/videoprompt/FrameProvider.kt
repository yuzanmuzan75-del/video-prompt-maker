package com.muse.videoprompt

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import java.io.File

/**
 * FrameProvider — ContentProvider minimal untuk membagikan file frame
 * (first_frame.png / last_frame.png) ke aplikasi lain, tanpa izin storage
 * dan tanpa AndroidX. Hanya melayani file di folder VideoPromptMaker milik
 * app sendiri; nama file dengan "/" atau ".." ditolak.
 */
class FrameProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri, projection: Array<String>?, selection: String?,
        selectionArgs: Array<String>?, sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? = "image/png"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int = 0

    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<String>?
    ): Int = 0

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val name = uri.lastPathSegment ?: return null
        if (name.contains("/") || name.contains("..")) return null
        val dir = File(
            context?.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
            "VideoPromptMaker"
        )
        val f = File(dir, name)
        if (!f.exists()) return null
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }
}
