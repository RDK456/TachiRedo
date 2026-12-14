package app.tachiredo.parsers

import dalvik.system.PathClassLoader
import org.koitharu.kotatsu.parsers.ParsersApi
import org.koitharu.kotatsu.parsers.ParsersBundle
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.PublicKey
import java.util.zip.ZipFile

/** Downloaded parsers on disk and the way from there into memory, after Kotatsu-Redo's (GPL-3.0). */
class ParserBundleStore(private val root: File, private val key: PublicKey, private val parent: ClassLoader) {

    fun readManifest(envelope: ByteArray): ParsersManifest = ParsersManifest.read(envelope, key)

    /**
     * Checks a downloaded archive against the signed manifest that names it and unpacks it. Nothing is taken from
     * the archive but the files the manifest lists, each of the size and hash given there.
     */
    fun install(envelope: ByteArray, archive: File): ParsersManifest {
        val manifest = readManifest(envelope)
        if (archive.length() != manifest.size || archive.inputStream().use { it.sha256() } != manifest.sha256) {
            throw IOException("The parsers are not the file the manifest was signed for")
        }
        val dir = directoryOf(manifest.version)
        val staging = File(root, "${dir.name}.new")
        staging.deleteRecursively()
        if (!staging.mkdirs()) throw IOException("Cannot create $staging")
        try {
            ZipFile(archive).use { zip ->
                for (dex in manifest.dex) {
                    val entry = zip.getEntry(dex.name) ?: throw IOException("${dex.name} is not in the parsers file")
                    val target = File(staging, dex.name)
                    val hash = zip.getInputStream(entry).use { input ->
                        target.outputStream().use { input.copyAndHash(it, limit = dex.size) }
                    }
                    if (target.length() != dex.size || hash != dex.sha256) {
                        throw IOException("${dex.name} is not the one the manifest was signed for")
                    }
                    // Android refuses to load code from a file that can still be written to
                    target.setReadOnly()
                }
            }
            File(staging, MANIFEST_FILE).writeBytes(envelope)
            dir.deleteRecursively()
            if (!staging.renameTo(dir)) throw IOException("Cannot move the parsers to $dir")
        } catch (e: Throwable) {
            staging.deleteRecursively()
            throw e
        }
        return manifest
    }

    /** Loads the parsers of [version]. The manifest kept with them is checked again for its signature. */
    fun load(version: Long): ParsersBundle {
        val dir = directoryOf(version)
        val manifest = readManifest(File(dir, MANIFEST_FILE).readBytes())
        if (manifest.version != version) throw IOException("The parsers in $dir are of another version")
        val files = manifest.dex.map { dex ->
            val file = File(dir, dex.name)
            if (file.inputStream().use { it.sha256() } != dex.sha256) throw IOException("${dex.name} is damaged")
            file.setReadOnly()
            file
        }
        val loader = BundleClassLoader(files.joinToString(File.pathSeparator) { it.absolutePath }, parent)
        val entry = loader.loadClass(ENTRY_POINT)
        check(entry.classLoader === loader) { "The parsers loaded are the app's own" }
        val bundle = entry.getField("INSTANCE").get(null) as ParsersBundle
        check(bundle.apiVersion == ParsersApi.VERSION) { "The parsers are for another version of the contract" }
        check(bundle.version == manifest.version && bundle.sources.isNotEmpty()) { "The parsers are not as said" }
        return bundle
    }

    fun newDownloadFile(): File {
        root.mkdirs()
        return File(root, "download.zip")
    }

    fun deleteAllExcept(version: Long) {
        val kept = directoryOf(version).name
        root.listFiles()?.filter { it.name != kept }?.forEach { it.deleteRecursively() }
    }

    private fun directoryOf(version: Long) = File(root, "v$version")

    /**
     * Looks in the downloaded parsers first for any class of theirs, and in the app for everything else: the app has
     * an older copy of every parser, which would win in the usual order.
     */
    private class BundleClassLoader(dexPath: String, parent: ClassLoader) : PathClassLoader(dexPath, parent) {
        override fun loadClass(name: String, resolve: Boolean): Class<*> {
            if (name.startsWith("org.koitharu.kotatsu.parsers.")) {
                findLoadedClass(name)?.let { return it }
                try {
                    return findClass(name)
                } catch (_: ClassNotFoundException) {
                    // Of the contract: the app's
                }
            }
            return super.loadClass(name, resolve)
        }
    }

    private companion object {
        const val ENTRY_POINT = "org.koitharu.kotatsu.parsers.core.ParsersBundleImpl"
        const val MANIFEST_FILE = "manifest.json"

        fun InputStream.sha256(): String = copyAndHash(null, Long.MAX_VALUE)

        fun InputStream.copyAndHash(output: OutputStream?, limit: Long): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val read = read(buffer)
                if (read < 0) break
                total += read
                if (total > limit) throw IOException("More data than the manifest was signed for")
                digest.update(buffer, 0, read)
                output?.write(buffer, 0, read)
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
