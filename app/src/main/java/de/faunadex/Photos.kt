package de.faunadex

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.InputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private const val EDGE = 1600

/** The camera's originals, until they are safely in the gallery. */
fun captureDir(context: Context) = File(context.filesDir, "capture").apply { mkdirs() }

/** The app's own reduced photos and the sound recordings; never part of a backup. */
fun mediaFile(context: Context, name: String) = File(File(context.noBackupFilesDir, "photos").apply { mkdirs() }, name)

fun newFileName(type: String): String = "Faunadex_" + DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS").format(LocalDateTime.now()) + type

/** Whether [open] starts like a picture; only reads its size. */
fun isPicture(open: () -> InputStream?): Boolean = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open()!!.use { BitmapFactory.decodeStream(it, null, bounds) }
    bounds.outWidth > 0
}.getOrDefault(false)

/** Why [saveCopy] failed: a readable picture can only have failed to be written. */
fun copyError(open: () -> InputStream?) =
    if (isPicture(open)) "Das Foto konnte nicht gespeichert werden. Ist der Speicher voll?"
    else "Das Foto konnte nicht gelesen werden."

/** Copies the original into the gallery album "Faunadex". Anything but a picture stays where it is. */
fun saveToGallery(context: Context, file: File): Boolean = runCatching {
    check(isPicture { file.inputStream() })
    if (Build.VERSION.SDK_INT >= 29) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Faunadex")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
        try {
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    } else {
        @Suppress("DEPRECATION")
        val album = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Faunadex")
        album.mkdirs()
        val target = file.copyTo(File(album, file.name), overwrite = true)
        MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf("image/jpeg"), null)
    }
}.isSuccess

/** Writes an upright copy with a long edge of about [EDGE] px as [name]; false when [open] is no picture. */
fun saveCopy(context: Context, name: String, open: () -> InputStream?): Boolean {
    val target = mediaFile(context, name)
    val tmp = File(target.path + ".tmp")
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        val long = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (long / (sample * 2) >= EDGE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = open()!!.use { BitmapFactory.decodeStream(it, null, options) }!!
        val orientation = runCatching {
            open()!!.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }
        }.getOrDefault(1)
        val scale = minOf(1f, EDGE.toFloat() / maxOf(bitmap.width, bitmap.height))
        val matrix = Matrix().apply {
            postScale(scale, scale)
            when (orientation) {
                2 -> postScale(-1f, 1f)
                3 -> postRotate(180f)
                4 -> postScale(1f, -1f)
                5 -> { postRotate(90f); postScale(-1f, 1f) }
                6 -> postRotate(90f)
                7 -> { postRotate(270f); postScale(-1f, 1f) }
                8 -> postRotate(270f)
            }
        }
        val upright = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        tmp.outputStream().use { check(upright.compress(Bitmap.CompressFormat.JPEG, 88, it)) }
        tmp.renameTo(target)
    } catch (e: Exception) {
        false
    } catch (e: OutOfMemoryError) {
        false
    } finally {
        tmp.delete()
    }
}
