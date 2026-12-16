package app.tachiredo.desktop

import java.io.File
import java.time.LocalDate

/** One copy of the library for each day the app was opened, the last fourteen kept. */
internal object TimeMachine {
    fun dir(root: File = Store.dataDir()) = File(root, "days")

    fun save(root: File = Store.dataDir(), today: String = LocalDate.now().toString()) {
        val library = File(root, "library.json")
        if (!library.exists() || library.length() == 0L) return
        val target = File(dir(root), "$today.json")
        if (!target.exists()) {
            target.parentFile.mkdirs()
            library.copyTo(target)
        }
        days(root).drop(14).forEach { it.delete() }
    }

    fun days(root: File = Store.dataDir()): List<File> =
        dir(root).listFiles { f -> f.extension == "json" }.orEmpty().sortedByDescending { it.name }
}

/** Saves downloaded pages again as WebP where that is clearly smaller. Page files have no extension, so names stay. */
internal object Shrink {
    fun folder(root: File): Pair<Int, Long> {
        var pages = 0
        var saved = 0L
        root.walkTopDown().filter { it.isFile && it.name != "done" && File(it.parentFile, "done").exists() }.toList().forEach { file ->
            runCatching {
                val original = file.readBytes()
                if (isWebp(original)) return@runCatching
                val image = org.jetbrains.skia.Image.makeFromEncoded(original)
                if (image.width > 16383 || image.height > 16383) return@runCatching
                val smaller = image.encodeToData(org.jetbrains.skia.EncodedImageFormat.WEBP, 82)?.bytes ?: return@runCatching
                if (!isWebp(smaller) || smaller.size > original.size * 0.85) return@runCatching
                val part = File(file.parentFile.parentFile, file.parentFile.name + "." + file.name + ".part")
                part.writeBytes(smaller)
                java.nio.file.Files.move(part.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                pages++
                saved += original.size - smaller.size
            }
        }
        return pages to saved
    }

    fun isWebp(bytes: ByteArray) = bytes.size > 12 && String(bytes, 0, 4) == "RIFF" && String(bytes, 8, 4) == "WEBP"
}
