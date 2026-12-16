package app.tachiredo.extras

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import com.hippo.unifile.UniFile
import java.io.ByteArrayOutputStream

/** Saves downloaded JPEG and PNG pages again as WebP where that is clearly smaller. */
object Shrink {
    class Result(val pages: Int, val savedBytes: Long)

    fun folder(root: UniFile, progress: (Int) -> Unit): Result {
        var pages = 0
        var saved = 0L
        var seen = 0
        fun walk(dir: UniFile) {
            val children = dir.listFiles().orEmpty()
            val names = children.mapTo(HashSet()) { it.name }
            for (file in children) {
                if (file.isDirectory) {
                    // A chapter still being downloaded is left alone
                    if (file.name?.endsWith("_tmp") != true) walk(file)
                    continue
                }
                val name = file.name ?: continue
                val extension = name.substringAfterLast('.', "").lowercase()
                if (extension !in setOf("jpg", "jpeg", "png")) continue
                val target = name.substringBeforeLast('.') + ".webp"
                if (target in names) continue
                progress(++seen)
                val gain = runCatching { one(dir, file, target) }.getOrDefault(0L)
                if (gain > 0) {
                    pages++
                    saved += gain
                }
            }
        }
        walk(root)
        return Result(pages, saved)
    }

    private fun one(dir: UniFile, file: UniFile, target: String): Long {
        val original = file.openInputStream().use { it.readBytes() }
        val bitmap = BitmapFactory.decodeByteArray(original, 0, original.size) ?: return 0
        // WebP cannot hold a picture longer than 16383 pixels
        if (bitmap.width > 16383 || bitmap.height > 16383) return 0
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        val out = ByteArrayOutputStream()
        val ok = bitmap.compress(format, 82, out)
        bitmap.recycle()
        val smaller = out.toByteArray()
        if (!ok || smaller.isEmpty() || smaller.size > original.size * 0.85) return 0
        val written = dir.createFile(target) ?: return 0
        try {
            written.openOutputStream().use { it.write(smaller) }
            check(written.length() == smaller.size.toLong())
        } catch (e: Throwable) {
            written.delete()
            throw e
        }
        // The page is never missing: the new file is complete before the old one goes
        if (!file.delete()) {
            written.delete()
            return 0
        }
        return (original.size - smaller.size).toLong()
    }
}
