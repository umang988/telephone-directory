package com.telephonedirectory.app.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.UUID
import kotlin.math.min

/**
 * Contact photos, kept as small square JPEGs in the app's own storage.
 * A contact stores only the file name, which is never reused.
 */
class PhotoStore(
    private val dir: File,
    private val resolver: ContentResolver,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val background = CoroutineScope(SupervisorJob() + io)
    private val cache = object : LruCache<String, ImageBitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    /** Copies a picture the user picked into the store, cut square and scaled down. Null if it cannot be read. */
    suspend fun import(uri: Uri): String? = store { resolver.openInputStream(uri) }

    /** Stores a picture that came inside an imported contacts file. Null if it cannot be read. */
    suspend fun import(bytes: ByteArray): String? = store { ByteArrayInputStream(bytes) }

    /** [open] gives a fresh stream of the picture each time it is called. */
    private suspend fun store(open: () -> InputStream?): String? = withContext(io) {
        try {
            val square = decodeSquare(open) ?: return@withContext null
            dir.mkdirs()
            val name = "${UUID.randomUUID()}.jpg"
            val file = File(dir, name)
            val written = try {
                file.outputStream().use { square.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            } catch (e: Exception) {
                file.delete()
                throw e
            }
            if (written) name else null.also { file.delete() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    fun cached(name: String, px: Int): ImageBitmap? = cache.get(key(name, px))

    /** The photo decoded for showing about [px] pixels wide, or null if the file is gone. */
    suspend fun load(name: String, px: Int): ImageBitmap? {
        cached(name, px)?.let { return it }
        return withContext(io) {
            val options = BitmapFactory.Options().apply { inSampleSize = sampleFor(px) }
            BitmapFactory.decodeFile(File(dir, name).path, options)
                ?.asImageBitmap()
                ?.also { cache.put(key(name, px), it) }
        }
    }

    /** The stored JPEG itself, for export, or null if the file is gone. Reads the disk: call it off the main thread. */
    fun bytesOf(name: String): ByteArray? = File(dir, name).takeIf { it.isFile }?.readBytes()

    fun delete(name: String) {
        background.launch { File(dir, name).delete() }
    }

    /**
     * Deletes photos that no contact uses. Only files written before [olderThan] go,
     * so a photo picked for a contact that is still being edited stays.
     */
    suspend fun sweep(keep: Set<String>, olderThan: Long) = withContext(io) {
        dir.listFiles()?.forEach { if (it.name !in keep && it.lastModified() < olderThan) it.delete() }
    }

    private fun key(name: String, px: Int) = "$name@${sampleFor(px)}"

    private fun decodeSquare(open: () -> InputStream?): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        (open() ?: return null).use { BitmapFactory.decodeStream(it, null, bounds) }
        val shortSide = min(bounds.outWidth, bounds.outHeight)
        if (shortSide <= 0) return null
        var sample = 1
        while (shortSide / (sample * 2) >= SIZE) sample *= 2
        val decoded = (open() ?: return null).use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val upright = upright(decoded, orientationOf(open))
        val side = min(upright.width, upright.height)
        val scale = min(1f, SIZE.toFloat() / side)
        // A tall picture is cut nearer its top, where faces usually are.
        val square = Bitmap.createBitmap(
            upright, (upright.width - side) / 2, (upright.height - side) / 4, side, side,
            Matrix().apply { setScale(scale, scale) }, true,
        )
        return square.onWhite()
    }

    private fun orientationOf(open: () -> InputStream?): Int = try {
        open()?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
    } catch (e: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }

    /** Turns the picture the way the camera's EXIF tag says it is meant to be seen. */
    private fun upright(bitmap: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> { m.setRotate(180f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.setRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> m.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.setRotate(-90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> m.setRotate(-90f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
    }

    /** JPEG has no transparency: see-through parts of a PNG become white rather than black. */
    private fun Bitmap.onWhite(): Bitmap {
        if (!hasAlpha()) return this
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(Color.WHITE)
            drawBitmap(this@onWhite, 0f, 0f, null)
        }
        return out
    }

    companion object {
        /** Width and height of a stored photo, in pixels. */
        const val SIZE = 512

        /** The largest power-of-two step down from [SIZE] that still leaves at least [px] pixels. */
        fun sampleFor(px: Int): Int {
            var sample = 1
            while (SIZE / (sample * 2) >= px) sample *= 2
            return sample
        }
    }
}
