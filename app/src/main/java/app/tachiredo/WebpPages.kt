package app.tachiredo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import com.hippo.unifile.UniFile
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import java.io.ByteArrayOutputStream

/** Rewrites a downloaded chapter's JPEG and PNG pages as WebP where that is smaller. */
object WebpPages {

    /** The largest side WebP can hold. */
    private const val MAX_SIDE = 16_383

    fun convert(dir: UniFile) {
        dir.listFiles().orEmpty().forEach { file ->
            val name = file.name ?: return@forEach
            if (name.substringAfterLast('.').lowercase() !in setOf("jpg", "jpeg", "png")) return@forEach
            // Whatever goes wrong, the page stays as it was downloaded
            try {
                page(dir, file, name)
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e)
            } catch (e: OutOfMemoryError) {
                logcat(LogPriority.WARN, e)
            }
        }
    }

    private fun page(dir: UniFile, file: UniFile, name: String) {
        val original = file.openInputStream().use { it.readBytes() }
        val bitmap = BitmapFactory.decodeByteArray(original, 0, original.size) ?: return
        val webp = try {
            if (bitmap.width > MAX_SIDE || bitmap.height > MAX_SIDE) return

            @Suppress("DEPRECATION")
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                Bitmap.CompressFormat.WEBP
            }
            ByteArrayOutputStream().also { if (!bitmap.compress(format, 85, it)) return }.toByteArray()
        } finally {
            bitmap.recycle()
        }
        if (webp.size >= original.size) return
        val target = dir.createFile(name.substringBeforeLast('.') + ".webp") ?: return
        try {
            target.openOutputStream().use { it.write(webp) }
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        file.delete()
    }
}
