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
    /** Names with no picture found, and when: looked up again after a while (a photo may be added). */
    private val missing = HashMap<String, Long>()
    private const val RETRY_MILLIS = 10 * 60_000L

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
        val missedAt = synchronized(missing) { missing[name] }
        if (missedAt != null && System.currentTimeMillis() - missedAt < RETRY_MILLIS) return null
        val found = runCatching {
            val file = fileFor(context, name)
            if (file.exists()) BitmapFactory.decodeFile(file.path)?.asImageBitmap() else null
        }.getOrNull() ?: contactPhoto(context, name)
        if (found != null) memory.put(name, found) else synchronized(missing) { missing[name] = System.currentTimeMillis() }
        return found
    }

    /** The photo saved for this name in the phone's contacts, if the contact has one. */
    private fun contactPhoto(context: Context, name: String): ImageBitmap? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        return runCatching {
            // Names can differ in case or spacing between apps and the contacts list.
            val photo = context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts.PHOTO_URI, ContactsContract.Contacts.PHOTO_THUMBNAIL_URI),
                "(${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} = ? COLLATE NOCASE OR ${ContactsContract.Contacts.DISPLAY_NAME_ALTERNATIVE} = ? COLLATE NOCASE)" +
                    " AND ${ContactsContract.Contacts.PHOTO_THUMBNAIL_URI} IS NOT NULL",
                arrayOf(name.trim(), name.trim()),
                null,
            )?.use { c -> if (c.moveToFirst()) c.getString(0) ?: c.getString(1) else null } ?: return null
            context.contentResolver.openInputStream(android.net.Uri.parse(photo))?.use {
                BitmapFactory.decodeStream(it)?.asImageBitmap()
            }
        }.getOrNull()
    }

    /** The photo of whoever this phone number belongs to in the contacts. */
    fun forNumber(context: Context, number: String): ImageBitmap? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        return runCatching {
            val uri = android.net.Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, android.net.Uri.encode(number))
            val photo = context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.PHOTO_URI, ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) ?: c.getString(1) else null } ?: return null
            context.contentResolver.openInputStream(android.net.Uri.parse(photo))?.use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
        }.getOrNull()
    }
}
