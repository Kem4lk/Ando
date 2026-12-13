package com.ando.launcher.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.ContactsContract
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import java.io.File
import java.security.MessageDigest

/**
 * Profile pictures for people, by display name. Saved to app-private storage whenever a chat
 * notification (WhatsApp, Telegram, ...) carries one, so they survive restarts; falls back to
 * the photo in the phone's contacts. Never leaves the device.
 */
object AvatarCache {
    private val memory = LruCache<String, ImageBitmap>(80)
    private val missing = HashSet<String>()

    private fun dir(context: Context) = File(context.filesDir, "avatars").apply { mkdirs() }

    private fun fileFor(context: Context, name: String): File {
        val hash = MessageDigest.getInstance("SHA-1").digest(name.trim().lowercase().toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir(context), "$hash.png")
    }

    fun save(context: Context, name: String, image: ImageBitmap) {
        if (name.isBlank()) return
        memory.put(name, image)
        synchronized(missing) { missing.remove(name) }
        runCatching {
            fileFor(context, name).outputStream().use { image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    fun get(context: Context, name: String): ImageBitmap? {
        if (name.isBlank()) return null
        memory.get(name)?.let { return it }
        if (synchronized(missing) { name in missing }) return null
        val found = runCatching {
            val file = fileFor(context, name)
            if (file.exists()) BitmapFactory.decodeFile(file.path)?.asImageBitmap() else null
        }.getOrNull() ?: contactPhoto(context, name)
        if (found != null) memory.put(name, found) else synchronized(missing) { missing.add(name) }
        return found
    }

    /** The photo saved for this name in the phone's contacts, if the contact has one. */
    private fun contactPhoto(context: Context, name: String): ImageBitmap? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        return runCatching {
            val id = context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts._ID),
                "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} = ? AND ${ContactsContract.Contacts.PHOTO_ID} IS NOT NULL",
                arrayOf(name.trim()),
                null,
            )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null } ?: return null
            val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)
            ContactsContract.Contacts.openContactPhotoInputStream(context.contentResolver, uri, true)?.use {
                BitmapFactory.decodeStream(it)?.asImageBitmap()
            }
        }.getOrNull()
    }
}
