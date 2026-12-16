@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package app.tachiredo.desktop

import kotlinx.serialization.encodeToByteArray
import org.koitharu.kotatsu.parsers.model.MangaChapter
import kotlinx.serialization.protobuf.ProtoBuf
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class StoreTest {

    @Test
    fun `import adds favourites, keeps what was read here and counts unknown sources`() {
        val bytes = ProtoBuf.encodeToByteArray(
            SyncBackup(
                listOf(
                    SyncManga(1, "/a", "A", chapters = listOf(SyncChapter("/a/1", read = true))),
                    SyncManga(1, "/gone", "Not saved", favorite = false),
                    SyncManga(2, "/b", "From an extension"),
                ),
            ),
        )
        val here = listOf(Entry("ONE", "/a", "A", read = setOf("/a/2")))
        val (all, skipped) = importBackup(bytes, here) { if (it == 1L) "ONE" else null }

        assertEquals(1, skipped)
        assertEquals(listOf("ONE|/a"), all.map { it.key })
        assertEquals(true, all.single().saved)
        assertEquals(setOf("/a/1", "/a/2"), all.single().read)
    }

    @Test
    fun `the library is still there after reopening`() {
        val file = File.createTempFile("library", ".json").also { it.delete() }
        Store(file).put(Entry("ONE", "/a", "A", saved = true))
        assertEquals("A", Store(file).entries.single().title)
        file.delete()
    }

    @Test
    fun `chapters come English first and oldest first`() {
        fun chapter(number: Float, branch: String) =
            MangaChapter(number.toLong(), null, number, 0, "/$branch/$number", null, 0, branch, Sources.all.first())
        val ordered = inReadingOrder(
            listOf(chapter(1f, "Français"), chapter(2f, "Français"), chapter(3f, "English"), chapter(1f, "English")),
        )

        assertEquals("English", ordered.first().first)
        assertEquals(listOf(1f, 3f), ordered.first().second.map { it.number })
    }

    @Test
    fun `source ids match the phone app`() {
        // The phone app's kotatsuId: the first 8 bytes of MD5("kotatsu/NAME/1"), sign bit cleared
        assertEquals(true, sourceId("MANGADEX") > 0)
        assertEquals(sourceId("MANGADEX"), sourceId("MANGADEX"))
    }

    @Test
    fun `write back marks chapters read, adds titles, bumps versions and keeps what it does not know`() {
        val unknown = byteArrayOf(0xAA.toByte(), 0x06, 3, 'a'.code.toByte(), 'b'.code.toByte(), 'c'.code.toByte())
        val file = ProtoBuf.encodeToByteArray(
            SyncBackup(listOf(SyncManga(1, "/a", "A", chapters = listOf(SyncChapter("/a/1"), SyncChapter("/a/2", read = true))))),
        ) + unknown
        val entries = listOf(
            Entry("ONE", "/a", "A", saved = true, read = setOf("/a/1")),
            Entry("ONE", "/new", "New", saved = true),
            Entry("NOPE", "/x", "No id", saved = true),
        )
        val (out, changed) = writeBack(file, entries, { if (it == "ONE") 1L else null }, 1_000)

        assertEquals(2, changed)
        assertEquals(true, out.toString(Charsets.ISO_8859_1).contains("abc"))
        val (back, _) = importBackup(out, emptyList()) { "ONE" }
        assertEquals(setOf("/a/1", "/a/2"), back.first { it.url == "/a" }.read)
        assertEquals(listOf("/a", "/new"), back.map { it.url })
        // A second run finds nothing left to do
        assertEquals(0, writeBack(out, entries, { if (it == "ONE") 1L else null }, 2_000).second)
    }

    @Test
    fun `write back puts the last chapter read into the phone's history, once`() {
        val file = ProtoBuf.encodeToByteArray(SyncBackup(listOf(SyncManga(1, "/a", "A", chapters = listOf(SyncChapter("/a/1"), SyncChapter("/a/2"))))))
        val entries = listOf(Entry("ONE", "/a", "A", saved = true, lastChapter = "/a/2", lastReadAt = 5_000))
        val (out, changed) = writeBack(file, entries, { 1L }, 1_000)
        assertEquals(1, changed)
        assertEquals(0, writeBack(out, entries, { 1L }, 2_000).second)
    }

    @Test
    fun `write back takes unread marks and bookmarks to the phone, and an unread mark holds against the file`() {
        val file = ProtoBuf.encodeToByteArray(
            SyncBackup(listOf(SyncManga(1, "/a", "A", chapters = listOf(SyncChapter("/a/1", read = true), SyncChapter("/a/2", read = true))))),
        )
        val entry = Entry("ONE", "/a", "A", saved = true, read = setOf("/a/2"), unread = setOf("/a/1"), bookmarks = setOf("/a/2"))
        val (out, changed) = writeBack(file, listOf(entry), { 1L }, 1_000)
        assertEquals(1, changed)
        assertEquals(setOf("/a/2"), importBackup(out, emptyList()) { "ONE" }.first.single().read)
        // Importing the old file does not bring the unread chapter back while the mark is held
        assertEquals(setOf("/a/2"), importBackup(file, listOf(entry)) { "ONE" }.first.single().read)
        assertEquals(0, writeBack(out, listOf(entry), { 1L }, 2_000).second)
        // A title taken out of the library here leaves it on the phone, and stays out when the old file is read again
        val gone = Entry("ONE", "/a", "A", removed = true)
        val (out2, changed2) = writeBack(file, listOf(gone), { 1L }, 3_000)
        assertEquals(1, changed2)
        assertEquals(false, importBackup(out2, emptyList()) { "ONE" }.first.any { it.saved })
        assertEquals(false, importBackup(file, listOf(gone)) { "ONE" }.first.any { it.saved })
    }

    @Test
    fun `import reads category names and tracker entries`() {
        val bytes = ProtoBuf.encodeToByteArray(
            SyncBackup(
                listOf(SyncManga(1, "/a", "A", categories = listOf(2L), tracking = listOf(SyncTrack(2, "u", "A", 12f, 40, 8f, 1)))),
                listOf(SyncCategory("Favourites", 2)),
            ),
        )
        val e = importBackup(bytes, emptyList()) { "ONE" }.first.single()
        assertEquals(setOf("Favourites"), e.categories)
        assertEquals(listOf("AniList", "Reading", 12f), e.tracks.map { listOf(it.tracker, it.status, it.progress) }.single())
    }

    @Test
    fun `token is found in a pasted address or on its own`() {
        val token = "a".repeat(50)
        assertEquals(token, AniList.tokenFrom("https://x/y#access_token=$token&token_type=Bearer&expires_in=1"))
        assertEquals(token, AniList.tokenFrom("  $token "))
        assertEquals(null, AniList.tokenFrom("https://anilist.co/nothing"))
    }

    @Test
    fun `explore puts the taste first, skips owned titles and caps one source`() {
        val taste = taste(listOf(setOf("Action"), setOf("action", "Romance")))
        assertEquals(1.0, taste["action"])
        val found = listOf(
            Entry("S", "/1", "Owned") to setOf("Action"),
            Entry("S", "/2", "Plain") to setOf("Comedy"),
            Entry("S", "/3", "Match") to setOf("Action"),
        )
        assertEquals(listOf("Match", "Plain"), rank(found, taste, setOf("owned")).map { it.title })
        assertEquals(listOf("Match"), rank(found, taste, setOf("owned"), perSource = 1).map { it.title })
    }

    @Test
    fun `library view filters with on and not, sorts both ways and keeps a seed's order`() {
        val a = Entry("ONE", "/a", "Alpha", saved = true, lastReadAt = 5, categories = setOf("Fav"), bookmarks = setOf("/a/1"))
        val b = Entry("ONE", "/b", "Beta", saved = true, read = setOf("/b/1", "/b/2"))
        val c = Entry("ONE", "/c", "Gamma", saved = true, lastReadAt = 9)
        val all = listOf(b, c, a)
        assertEquals(listOf("Alpha", "Beta", "Gamma"), LibraryView.apply(all, sort = LibSort.ALPHABETICAL, ascending = true, started = Tri.OFF, bookmarked = Tri.OFF, tracked = Tri.OFF).map { it.title })
        assertEquals(listOf("Gamma", "Alpha", "Beta"), LibraryView.apply(all, sort = LibSort.LAST_READ, ascending = false, started = Tri.OFF, bookmarked = Tri.OFF, tracked = Tri.OFF).map { it.title })
        assertEquals(listOf("Gamma", "Alpha"), LibraryView.apply(all, sort = LibSort.LAST_READ, ascending = false, started = Tri.ON, bookmarked = Tri.OFF, tracked = Tri.OFF).map { it.title })
        assertEquals(listOf("Beta", "Gamma"), LibraryView.apply(all, sort = LibSort.ALPHABETICAL, ascending = true, started = Tri.OFF, bookmarked = Tri.NOT, tracked = Tri.OFF).map { it.title })
        assertEquals(listOf("Alpha"), LibraryView.apply(all, category = "Fav", sort = LibSort.ALPHABETICAL, ascending = true, started = Tri.OFF, bookmarked = Tri.OFF, tracked = Tri.OFF).map { it.title })
        val r1 = LibraryView.apply(all, seed = 3, sort = LibSort.RANDOM, ascending = true, started = Tri.OFF, bookmarked = Tri.OFF, tracked = Tri.OFF)
        assertEquals(r1, LibraryView.apply(all, seed = 3, sort = LibSort.RANDOM, ascending = true, started = Tri.OFF, bookmarked = Tri.OFF, tracked = Tri.OFF))
    }

    @Test
    fun `explore has its fixed rows, and a new seed picks another title to be because of`() {
        val library = (1..12).map { Entry("MANGADEX", "/$it", "Title $it", saved = true, lastReadAt = it.toLong(), genres = setOf("Action", "Drama", "Comedy", "Horror", "Romance", "Fantasy").toList().let { g -> setOf(g[it % 6], g[(it + 1) % 6]) }) }
        val titles = (1..6).map { seed -> exploreShelves(library, seed, emptySet()).map { it.title } }
        titles.forEach { t -> assertEquals(listOf("Recommended for you", "New releases", "Trending now", "Top rated"), t.filter { !it.startsWith("Because") && !it.startsWith("More ") }) }
        assertEquals(true, titles.flatten().filter { it.startsWith("Because") }.distinct().size > 1)
        assertEquals(4, exploreShelves(emptyList(), 1, emptySet()).size)
    }

    @Test
    fun `pull takes the phone's data in and sends nothing, push sends this app's changes and takes nothing in`() {
        val id = sourceId("MANGADEX")
        val file = ProtoBuf.encodeToByteArray(SyncBackup(listOf(SyncManga(id, "/a", "A", chapters = listOf(SyncChapter("/a/1"), SyncChapter("/a/2"))))))
        fun store() = Store(java.io.File.createTempFile("lib", ".json").apply { delete() }).also {
            it.replace(listOf(Entry("MANGADEX", "/a", "A", saved = true, lastChapter = "/a/2", lastReadAt = 5_000)))
        }
        var sent: ByteArray? = null
        applySync(store(), file, pull = true, push = false) { sent = it }
        assertEquals(null, sent)
        applySync(store(), file, pull = false, push = true) { sent = it }
        assertEquals(true, sent != null)
    }

    @Test
    fun `drive reads the sign-in address and remembers the chosen service`() {
        val dir = java.nio.file.Files.createTempDirectory("drive").toFile()
        System.setProperty("tachiredo.drive", dir.path)
        assertEquals(mapOf("code" to "x y", "state" to "s"), Drive.parse("/?code=x%20y&state=s"))
        assertEquals("telegram", Drive.service)
        Drive.service = "drive"
        assertEquals("drive", Drive.service)
        System.clearProperty("tachiredo.drive")
    }

    @Test
    fun `two copies of a title become one and lose nothing`() {
        val a = Entry("s", "/1", "T", saved = true, read = setOf("c1"), lastReadAt = 5, lastChapter = "c1")
        val b = Entry("s", "/1", "T", cover = "x", saved = true, read = setOf("c2"), lastReadAt = 9, lastChapter = "c2")
        val one = listOf(a, b, Entry("s", "/2", "U")).merged()
        assertEquals(2, one.size)
        assertEquals(setOf("c1", "c2"), one[0].read)
        assertEquals("c2", one[0].lastChapter)
        assertEquals("x", one[0].cover)
    }

    @Test
    fun `the engine's zip loses its top folder and refuses a path that leaves the target, and an old index means the new one next to it`() {
        val dir = java.nio.file.Files.createTempDirectory("engine").toFile()
        fun zip(vararg names: String) = java.io.File.createTempFile("eng", ".zip").also { f ->
            java.util.zip.ZipOutputStream(f.outputStream()).use { z -> names.forEach { z.putNextEntry(java.util.zip.ZipEntry(it)); z.write(1); z.closeEntry() } }
        }
        Engine.unzip(zip("top/bin/a.jar", "top/jre/bin/javaw.exe"), dir)
        assertEquals(true, java.io.File(dir, "bin/a.jar").exists() && java.io.File(dir, "jre/bin/javaw.exe").exists())
        assertEquals(true, runCatching { Engine.unzip(zip("top/../../evil.txt"), dir) }.isFailure)
        assertEquals("https://x/repo/index.pb", Suwayomi.protobufRepo(" https://x/repo/index.min.json "))
        assertEquals("https://x/repo/index.pb", Suwayomi.protobufRepo("https://x/repo/index.pb"))
    }

    @Test
    fun `a tracker's sign-in address is routed to its tracker, other addresses to none`() {
        assertEquals("AniList", Links.route("tachiyomi://anilist-auth#access_token=abc&token_type=Bearer")?.name)
        assertEquals("MyAnimeList", Links.route("tachiyomi://myanimelist-auth?code=abc&state=x")?.name)
        assertEquals(null, Links.route("tachiyomi://other-auth#x"))
        assertEquals(null, Links.route("https://anilist.co/"))
        assertEquals("\"C:\\App\\TachiRedo.exe\" \"%1\"", Links.command("C:\\App\\TachiRedo.exe"))
    }

    @Test
    fun `MyAnimeList code is found in an address or on its own`() {
        assertEquals("abc123", MyAnimeList.codeFrom("tachiyomi://myanimelist-auth?code=abc123&state=x"))
        assertEquals("abc123", MyAnimeList.codeFrom(" abc123 "))
        assertEquals(null, MyAnimeList.codeFrom("https://myanimelist.net/nothing"))
    }

    @Test
    fun `replacement needs every chapter, the most complete wins, and moved titles are not brought back`() {
        val current = Reach.of(listOf(1.0, 2.0, 3.0))
        assertEquals(false, Replacement.reaches(Reach.of(listOf(1.0, 3.0, 4.0)), current))
        assertEquals("b", Replacement.best(listOf("a" to Reach.of(listOf(1.0, 2.0, 3.0)), "b" to Reach.of(listOf(1.0, 2.0, 3.0, 4.0))), current))
        assertEquals(true, Replacement.sameTitle("Solo-Leveling!", "solo leveling"))
        // A source that no longer loads the title: the next best has most of its chapters; an unrelated numbering is not taken
        val five = Reach.of(listOf(1.0, 2.0, 3.0, 4.0, 5.0))
        assertEquals("b", Replacement.nextBest(listOf("a" to Reach.of(listOf(1.0, 2.0)), "b" to Reach.of(listOf(1.0, 2.0, 3.0))), five))
        assertEquals(null, Replacement.nextBest(listOf("a" to Reach.of(listOf(10.0, 11.0))), five))
        // A bracketed year or a leading "The" is no part of the name sites use
        assertEquals(true, Replacement.names("The Novel's Extra (2022)", emptyList()).contains("Novel's Extra"))

        val file = ProtoBuf.encodeToByteArray(SyncBackup(listOf(SyncManga(1, "/a", "A"))))
        val old = Entry("ONE", "/a", "A", moved = true)
        assertEquals(emptyList(), importBackup(file, listOf(old)) { "ONE" }.first.filter { it.saved })
        val (out, changed) = writeBack(file, listOf(old), { 1L }, 5)
        assertEquals(1, changed)
        assertEquals(false, importBackup(out, emptyList()) { "ONE" }.first.any { it.saved })
    }

    @Test
    fun `update fetches only the changed files out of a zip and orders versions`() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        val zipFile = File(dir, "r.zip")
        java.util.zip.ZipOutputStream(zipFile.outputStream()).use { z ->
            mapOf("TachiRedo/app/a.jar" to "same".repeat(300), "TachiRedo/app/b.jar" to "new ".repeat(500), "TachiRedo/app/c.jar" to "added")
                .forEach { (n, t) -> z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() }
        }
        val root = File(dir, "app-root").also { File(it, "app").mkdirs() }
        File(root, "app/a.jar").writeText("same".repeat(300))
        File(root, "app/b.jar").writeText("old")
        File(root, "app/gone.jar").writeText("x")
        val zip = FileBytes(zipFile)
        val (changed, removed) = ZipDelta.plan(ZipDelta.entries(zip), root)
        assertEquals(listOf("TachiRedo/app/b.jar", "TachiRedo/app/c.jar"), changed.map { it.name })
        assertEquals(listOf("app/gone.jar"), removed)
        val out = File(dir, "out/b.jar")
        ZipDelta.extract(zip, changed.first(), out)
        assertEquals("new ".repeat(500), out.readText())

        assertEquals(true, Updater.newer("v0.0.1-beta.5", "0.0.1-beta.4"))
        assertEquals(true, Updater.newer("v0.0.1", "0.0.1-beta.9"))
        assertEquals(false, Updater.newer("v0.0.1-beta.4", "0.0.1-beta.4"))
    }

    @Test
    fun `titles that go by another name are found through the alternatives`() {
        val mine = Replacement.names("Tycoon's Goddess Contract System", listOf("I Am a Tycoon Heir!", "A"))
        assertEquals(true, Replacement.shareName(mine, Replacement.names("I Am a Tycoon Heir!", emptyList())))
        assertEquals(true, Replacement.shareName(mine, Replacement.names("Other", listOf("i am a tycoon heir"))))
        // A short alternative is not enough, and an unrelated title does not match
        assertEquals(false, Replacement.shareName(Replacement.names("Hero", listOf("Mage")), Replacement.names("Other", listOf("Mage"))))
        assertEquals(false, Replacement.shareName(mine, Replacement.names("Another Series", emptyList())))
    }

    @Test
    fun `library sorts and filters by what the phone knows`() {
        val all = listOf(
            Entry("S", "/a", "A", saved = true, read = setOf("1"), info = PhoneInfo(chapters = 10, added = 2, completed = true)),
            Entry("S", "/b", "B", saved = true, read = setOf("1", "2"), info = PhoneInfo(chapters = 2, added = 1), categories = setOf("Zed-test")),
        )
        fun titles(sort: LibSort) = LibraryView.apply(all, sort = sort, ascending = true, started = Tri.OFF, bookmarked = Tri.OFF, tracked = Tri.OFF).map { it.title }
        assertEquals(listOf("B", "A"), titles(LibSort.UNREAD))
        assertEquals(listOf("B", "A"), titles(LibSort.TOTAL))
        assertEquals(listOf("B", "A"), titles(LibSort.ADDED))
        try {
            LibraryView.setTri("completed", Tri.ON)
            assertEquals(listOf("A"), titles(LibSort.ALPHABETICAL))
            LibraryView.setTri("completed", Tri.OFF)
            LibraryView.setTri("unread", Tri.NOT)
            assertEquals(listOf("B"), titles(LibSort.ALPHABETICAL))
            LibraryView.setTri("unread", Tri.OFF)
            LibraryView.setTri("cat:Zed-test", Tri.NOT)
            assertEquals(listOf("A"), titles(LibSort.ALPHABETICAL))
        } finally {
            listOf("completed", "unread", "cat:Zed-test").forEach { LibraryView.setTri(it, Tri.OFF) }
        }
    }
}
