package app.tachiredo.desktop

import kotlinx.coroutines.sync.withPermit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Credentials
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.parsers.model.MangaPage
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.MangaState
import org.koitharu.kotatsu.parsers.model.MangaTag
import java.io.File
import java.io.IOException

/** Entries from the server's sources are named `sw:<source id>`; the id is the one the phone gives the same extension. */
const val SERVER_SOURCE = "sw:"

internal class ServerMangaSource(override val name: String) : MangaSource

@Serializable
private class ServerConfig(val url: String = "http://127.0.0.1:4567", val user: String = "", val password: String = "")

class ServerSource(val id: Long, val name: String, val lang: String, val nsfw: Boolean, val latest: Boolean)

class ServerExtension(val pkg: String, val name: String, val lang: String, val version: String, val installed: Boolean, val update: Boolean, val nsfw: Boolean)

/**
 * Reads Mihon/Komikku extensions through a Suwayomi-Server, a separate program that runs them: the PC app cannot,
 * as they are Android code. Everything here is plain GraphQL over HTTP; nothing is installed by this app.
 */
internal object Suwayomi {
    private val file get() = File(Store.dataDir(), "suwayomi.json")
    private val json = Json { ignoreUnknownKeys = true }
    private var config = runCatching { json.decodeFromString<ServerConfig>(file.readText()) }.getOrDefault(ServerConfig())

    private val sourcesFile get() = File(Store.dataDir(), "suwayomi-sources.json")

    /** The server's sources, loaded when the Browse page opens and kept for next time, so a title's source can be named without a request. */
    val sources = mutableStateListOf<ServerSource>().also { list ->
        runCatching {
            json.parseToJsonElement(sourcesFile.readText()).jsonArray.forEach {
                val o = it.jsonObject
                list.add(ServerSource(o["id"]!!.str()!!.toLong(), o["name"]!!.str()!!, o["lang"]!!.str()!!, o["nsfw"]!!.str() == "true", o["latest"]!!.str() == "true"))
            }
        }
    }

    /** The name a title from the phone's source [id] gets here: the server's, when it has that extension. */
    fun nameFor(id: Long) = if (sources.any { it.id == id }) "$SERVER_SOURCE$id" else "$PHONE_ONLY$id"

    /** Titles that came from phone-only sources move onto the server's, where it has the same extension: same address, so read marks stay. */
    fun adopt(entries: List<Entry>): List<Entry> = entries.map {
        val id = it.source.removePrefix(PHONE_ONLY).toLongOrNull()
        val builtIn = id?.let { n -> Sources.byPhoneId[n]?.name }
        when {
            !it.source.startsWith(PHONE_ONLY) || id == null -> it
            builtIn != null -> it.copy(source = builtIn)
            sources.any { s -> s.id == id } -> it.copy(source = "$SERVER_SOURCE$id")
            else -> it
        }
    }

    /** Extensions in the repositories that carry the sources the library's phone-only titles come from, and how many titles each one covers. */
    suspend fun missingExtensions(entries: List<Entry>): Map<String, Int> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val want = entries.filter { it.source.startsWith(PHONE_ONLY) }
            .mapNotNull { it.source.removePrefix(PHONE_ONLY).toLongOrNull() }
            .filter { id -> sources.none { it.id == id } }
            .groupingBy { it }.eachCount()
        if (want.isEmpty()) return@withContext emptyMap()
        val pkgOf = mutableMapOf<Long, String>()
        listed().forEach { o ->
            val pkg = (o["pkg"] ?: o["packageName"])?.jsonPrimitive?.contentOrNull ?: return@forEach
            o["sources"]?.jsonArray?.forEach { s -> s.jsonObject["id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()?.let { pkgOf.putIfAbsent(it, pkg) } }
        }
        val out = linkedMapOf<String, Int>()
        want.forEach { (id, n) -> pkgOf[id]?.let { out.merge(it, n, Int::plus) } }
        out
    }

    /** Every extension the repositories list. A repository that cannot be read adds nothing. */
    private suspend fun listed(): List<JsonObject> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        repos().flatMap { r ->
            runCatching {
                val address = if (r.endsWith("/index.pb")) r.removeSuffix("pb") + "json" else r
                val text = Sources.httpClient.newCall(Request.Builder().url(address).build()).execute().use { it.body.string() }
                val root = json.parseToJsonElement(text)
                val list = if (root is JsonArray) root else root.jsonObject["extensionList"]!!.jsonObject["extensions"]!!.jsonArray
                list.map { it.jsonObject }
            }.getOrDefault(emptyList())
        }
    }

    private var mixedRead = false

    /**
     * Packages and source ids marked as mixed: mostly ordinary titles with some 18+ ones. The engine calls them 18+,
     * which hid MangaDex and the like; the phone shows them, so the PC does too.
     */
    private suspend fun mixed(): Set<String> {
        if (!mixedRead) runCatching {
            val marked = listed().filter { it["contentWarning"]?.jsonPrimitive?.contentOrNull == "CONTENT_WARNING_MIXED" }
            val ids = marked.flatMap { o ->
                listOfNotNull((o["pkg"] ?: o["packageName"])?.jsonPrimitive?.contentOrNull) +
                    o["sources"]?.jsonArray?.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }.orEmpty()
            }
            if (ids.isNotEmpty()) {
                Options.set("mixed_sources", ids.joinToString(" "))
                mixedRead = true
            }
        }
        return Options["mixed_sources", ""].split(' ').toSet()
    }

    private val deadKnown = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    /**
     * Sources of installed extensions no repository lists any more that also fail to open a page: many dropped ones
     * still work. Each is asked once a run, and nothing is concluded while offline.
     */
    suspend fun deadSources(entries: List<Entry>): Set<String> {
        val dropped = gql("{ extensions { nodes { isInstalled isObsolete source { nodes { id } } } } }")["extensions"]!!.jsonObject["nodes"]!!.jsonArray
            .map { it.jsonObject }
            .filter { it["isInstalled"]?.str() == "true" && it["isObsolete"]?.str() == "true" }
            .flatMap { o -> o["source"]!!.jsonObject["nodes"]!!.jsonArray.mapNotNull { it.jsonObject["id"]?.str() } }
            .mapTo(HashSet()) { SERVER_SOURCE + it }
        return entries.filter { it.saved && it.source in dropped }.groupBy { it.source }.filter { (source, titles) ->
            deadKnown[source] ?: if (!answers("https://raw.githubusercontent.com/keiyoushi/extensions/repo/index.json")) {
                false
            } else {
                // Up to three titles, so that one the site removed does not condemn the whole source
                titles.take(3).none { opens(it) }.also { deadKnown[source] = it }
            }
        }.keys
    }

    private suspend fun opens(entry: Entry): Boolean = try {
        kotlinx.coroutines.withTimeoutOrNull(30_000) {
            val chapter = details(entry).chapters.orEmpty().firstOrNull()
            chapter != null && pages(chapter).isNotEmpty()
        } == true
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    /** Installs each of [pkgs] on the engine (one that fails does not stop the others), then reloads the sources. Returns how many went in. */
    suspend fun installMissing(pkgs: Collection<String>): Int {
        var n = 0
        pkgs.forEach { p -> runCatching { change(p, install = true); n++ } }
        runCatching { loadSources() }
        return n
    }

    var url: String
        get() = config.url
        set(v) = save(ServerConfig(v.trim().trimEnd('/'), config.user, config.password))
    var user: String
        get() = config.user
        set(v) = save(ServerConfig(config.url, v, config.password))
    var password: String
        get() = config.password
        set(v) = save(ServerConfig(config.url, config.user, v))

    /** For tests: sets the server without writing the user's settings file. */
    internal fun useTemporarily(url: String, user: String = "", password: String = "") { config = ServerConfig(url, user, password) }

    private fun save(c: ServerConfig) {
        config = c
        runCatching { file.parentFile.mkdirs(); file.writeText(json.encodeToString(ServerConfig.serializer(), c)) }
    }

    fun isServerSource(name: String) = name.startsWith(SERVER_SOURCE)
    fun source(name: String) = sources.firstOrNull { SERVER_SOURCE + it.id == name }

    /** The source's own name, for showing next to a title. */
    fun label(name: String) = source(name)?.name ?: if (isServerSource(name)) "Server source" else ""

    /** Puts the server's login on requests to it (pictures included), and on nothing else. */
    val auth = Interceptor { chain: Interceptor.Chain ->
        val request = chain.request()
        if (config.user.isNotEmpty() && request.url.toString().startsWith(config.url) && request.header("Authorization") == null) {
            chain.proceed(request.newBuilder().header("Authorization", Credentials.basic(config.user, config.password)).build())
        } else {
            chain.proceed(request)
        }
    }

    internal fun absolute(path: String?) = path?.let { if (it.startsWith("http")) it else config.url + it }

    private suspend fun gql(query: String): JsonObject = withContext(Dispatchers.IO) {
        val body = buildJsonObject { put("query", query) }.toString().toRequestBody("application/json".toMediaType())
        val request = Request.Builder().url("${config.url}/api/graphql").post(body).build()
        val text = Sources.httpClient.newCall(request).execute().use { r ->
            if (r.code == 401) throw IOException("The server wants a user name and password")
            if (!r.isSuccessful) throw IOException("The server answered ${r.code}")
            r.body.string()
        }
        val root = json.parseToJsonElement(text).jsonObject
        root["errors"]?.jsonArray?.firstOrNull()?.let {
            // The server's text carries a long stack trace; only its first line is for the person
            val first = it.jsonObject["message"]?.str()?.lineSequence()?.firstOrNull().orEmpty()
            val code = Regex("HTTP error (\\d+)").find(first)?.groupValues?.get(1)
            throw IOException(if (code != null) "This source's website answered with error $code. It may be down or blocking requests; try again later." else first.ifEmpty { "The server refused the request" })
        }
        root["data"]?.jsonObject ?: throw IOException("The server sent nothing back")
    }

    private fun JsonElement.str() = (this as? JsonPrimitive)?.contentOrNull

    private fun q(s: String) = Json.encodeToString(s)

    suspend fun check(): String {
        val d = gql("{ sources { nodes { id } } }")
        return "Connected: ${d["sources"]!!.jsonObject["nodes"]!!.jsonArray.size} sources installed"
    }

    suspend fun loadSources(): List<ServerSource> {
        val d = gql("{ sources { nodes { id displayName lang isNsfw supportsLatest } } }")
        val mixed = mixed()
        val found = d["sources"]!!.jsonObject["nodes"]!!.jsonArray.map {
            val o = it.jsonObject
            ServerSource(o["id"]!!.str()!!.toLong(), o["displayName"]?.str() ?: "", o["lang"]?.str() ?: "", o["isNsfw"]?.str() == "true" && o["id"]!!.str()!! !in mixed, o["supportsLatest"]?.str() != "false")
        }.filter { it.id != 0L }.sortedBy { it.name.lowercase() }
        sources.clear()
        sources.addAll(found)
        runCatching {
            sourcesFile.parentFile.mkdirs()
            sourcesFile.writeText(JsonArray(found.map { f -> buildJsonObject { put("id", f.id.toString()); put("name", f.name); put("lang", f.lang); put("nsfw", f.nsfw.toString()); put("latest", f.latest.toString()) } }).toString())
        }
        return found
    }

    suspend fun extensions(): List<ServerExtension> =
        mixed().let { mixed -> gql("{ extensions { nodes { pkgName name lang versionName isInstalled hasUpdate isNsfw } } }")["extensions"]!!.jsonObject["nodes"]!!.jsonArray.map {
            val o = it.jsonObject
            ServerExtension(
                o["pkgName"]!!.str()!!, o["name"]?.str() ?: "", o["lang"]?.str() ?: "", o["versionName"]?.str() ?: "",
                o["isInstalled"]?.str() == "true", o["hasUpdate"]?.str() == "true", o["isNsfw"]?.str() == "true" && o["pkgName"]!!.str()!! !in mixed,
            )
        } }
            // Repositories that moved on answer old apps with these two in place of their list
            .filterNot { it.name == "Outdated App" || it.name.startsWith("Update to Mihon") }

    /** Asks the repositories for their lists again. */
    // A server that has just been given a repository can answer the first ask with an empty list: asked once more
    suspend fun refreshExtensions() {
        val ask = "mutation { fetchExtensions(input: {}) { extensions { pkgName } } }"
        val list = gql(ask)["fetchExtensions"]?.jsonObject?.get("extensions")?.jsonArray
        if (list.isNullOrEmpty() && repos().isNotEmpty()) { kotlinx.coroutines.delay(2_000); gql(ask) }
    }

    suspend fun change(pkg: String, install: Boolean? = null, update: Boolean? = null, uninstall: Boolean? = null) {
        val patch = listOfNotNull(install?.let { "install: $it" }, update?.let { "update: $it" }, uninstall?.let { "uninstall: $it" }).joinToString()
        gql("mutation { updateExtension(input: {id: ${q(pkg)}, patch: {$patch}}) { extension { pkgName } } }")
    }

    // Newer servers keep repositories as "extension stores". Ones added before that are still in the old setting, so both are read
    suspend fun repos(): List<String> = (stores().orEmpty() + settingRepos()).distinct()

    private suspend fun settingRepos(): List<String> =
        gql("{ settings { extensionRepos } }")["settings"]!!.jsonObject["extensionRepos"]!!.jsonArray.mapNotNull { it.str() }

    private suspend fun setSettingRepos(list: List<String>) {
        gql("mutation { setSettings(input: {settings: {extensionRepos: [${list.joinToString { q(it) }}]}}) { settings { extensionRepos } } }")
    }

    /** Null on a server from before extension stores. */
    private suspend fun stores(): List<String>? = try {
        gql("{ extensionStores { nodes { indexUrl } } }")["extensionStores"]!!.jsonObject["nodes"]!!.jsonArray.mapNotNull { it.jsonObject["indexUrl"]?.str() }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private suspend fun addStore(url: String): Boolean = try {
        gql("mutation { addExtensionStore(input: {indexUrl: ${q(url)}}) { extensionStore { indexUrl } } }")
        true
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    private suspend fun removeStore(url: String) {
        gql("mutation { removeExtensionStore(input: {indexUrl: ${q(url)}}) { clientMutationId } }")
    }

    /** Repositories that moved to the new index answer the old address with "Outdated App" only: they are moved over. */
    suspend fun upgradeRepos() {
        if (stores() == null) return
        val all = repos()
        if (all.none { protobufRepo(it) != it } && settingRepos().isEmpty()) return
        setRepos(all)
        runCatching { refreshExtensions() }
    }

    /** The new index that sits next to a repository's old one. */
    internal fun protobufRepo(url: String) = url.trim().let { if (it.endsWith("/index.min.json")) it.removeSuffix("index.min.json") + "index.pb" else it }

    private suspend fun answers(url: String) = withContext(Dispatchers.IO) {
        runCatching { Sources.httpClient.newCall(Request.Builder().url(url).build()).execute().use { it.isSuccessful } }.getOrDefault(false)
    }

    suspend fun setRepos(list: List<String>) {
        val wanted = list.map { it.trim() }.distinct()
        var have = stores() ?: return setSettingRepos(wanted)
        val known = have + settingRepos()
        if (known.size > have.size) {
            // Emptying the old setting empties the stores too, so it comes first, and not at all while offline
            if (wanted.none { answers(protobufRepo(it)) || answers(it) }) throw IOException("The repositories cannot be reached right now. Check the internet and try again.")
            setSettingRepos(emptyList())
            have = stores().orEmpty()
        }
        (have - wanted.toSet()).forEach { removeStore(it) }
        wanted.forEach { url ->
            val new = protobufRepo(url)
            if (new != url && (new in have || addStore(new))) {
                if (url in have) removeStore(url)
            } else if (url !in have && !addStore(url) && url !in known) {
                throw IOException("That address is not an extension repository this app can read.")
            }
        }
    }

    private fun mangaOf(o: JsonObject, source: MangaSource): Manga {
        val id = o["id"]!!.str()!!
        val sourceId = (o["sourceId"]?.str() ?: source.name.removePrefix(SERVER_SOURCE))
        o["url"]?.str()?.let { serverIds["$sourceId|$it"] = id.toInt() }
        return Manga(
            id = id.toLong(),
            title = o["title"]?.str() ?: "",
            altTitles = emptySet(),
            url = o["url"]?.str() ?: id,
            publicUrl = o["realUrl"]?.str() ?: "",
            rating = -1f,
            contentRating = null,
            coverUrl = absolute(o["thumbnailUrl"]?.str()),
            tags = o["genre"]?.jsonArray?.mapNotNull { it.str() }?.map { MangaTag(it, it, source) }?.toSet().orEmpty(),
            state = when (o["status"]?.str()) {
                "ONGOING" -> MangaState.ONGOING
                "COMPLETED", "PUBLISHING_FINISHED" -> MangaState.FINISHED
                "CANCELLED" -> MangaState.ABANDONED
                "ON_HIATUS" -> MangaState.PAUSED
                else -> null
            },
            authors = listOfNotNull(o["author"]?.str(), o["artist"]?.str()).toSet(),
            description = o["description"]?.str(),
            source = source,
        )
    }

    suspend fun list(sourceName: String, latest: Boolean, query: String, page: Int = 1): List<Manga> {
        val id = sourceName.removePrefix(SERVER_SOURCE)
        val type = if (query.isNotEmpty()) "SEARCH" else if (latest) "LATEST" else "POPULAR"
        val search = if (query.isNotEmpty()) ", query: ${q(query)}" else ""
        val d = gql("mutation { fetchSourceManga(input: {source: ${q(id)}, type: $type, page: $page$search}) { mangas { id sourceId url title thumbnailUrl } } }")
        val source = ServerMangaSource(sourceName)
        return d["fetchSourceManga"]!!.jsonObject["mangas"]!!.jsonArray.map { mangaOf(it.jsonObject, source) }
    }

    /** The server's own number for a title; it keeps the address the extension gave, which is the one the phone has. */
    private val serverIds = java.util.concurrent.ConcurrentHashMap<String, Int>()

    private suspend fun serverId(entry: Entry): Int {
        val sourceId = entry.source.removePrefix(SERVER_SOURCE)
        val key = "$sourceId|${entry.url}"
        serverIds[key]?.let { return it }
        val known = gql("{ mangas(condition: {sourceId: ${q(sourceId)}, url: ${q(entry.url)}}) { nodes { id } } }")["mangas"]!!.jsonObject["nodes"]!!.jsonArray
        known.firstOrNull()?.jsonObject?.get("id")?.str()?.toInt()?.let { serverIds[key] = it; return it }
        // Not on the server yet: a search for its name brings it in. A long name may only be found by part of it,
        // and a site that changed the title's address still lists it under the same name
        val names = Replacement.names(entry.title, emptySet())
        for (query in Replacement.queries(names)) {
            val found = list(entry.source, latest = false, query = query)
            serverIds[key]?.let { return it }
            found.firstOrNull { Replacement.shareName(names, Replacement.names(it.title, it.altTitles)) }?.let { return it.id.toInt() }
        }
        throw IOException("The server's source does not list \"${entry.title}\" any more")
    }

    private val coverTried = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun needsCover(entry: Entry) =
        entry.saved && isServerSource(entry.source) && entry.cover?.startsWith(config.url) != true && entry.key !in coverTried

    /** Gives library titles on the server's sources the server's own copy of their cover. Each title is tried once per run. */
    suspend fun fixCovers(store: Store) {
        val gate = kotlinx.coroutines.sync.Semaphore(3)
        kotlinx.coroutines.coroutineScope {
            store.entries.filter { needsCover(it) && sources.any { s -> "$SERVER_SOURCE${s.id}" == it.source } }.forEach { entry ->
                launch {
                    gate.withPermit {
                        try {
                            val m = gql("mutation { fetchManga(input: {id: ${serverId(entry)}}) { manga { thumbnailUrl } } }")
                            val cover = absolute(m["fetchManga"]!!.jsonObject["manga"]!!.jsonObject["thumbnailUrl"]?.str())
                            coverTried.add(entry.key)
                            if (cover != null) withContext(kotlinx.coroutines.Dispatchers.Main) { store.put(store.get(entry).copy(cover = cover)) }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            coverTried.add(entry.key)
                        }
                    }
                }
            }
        }
    }

    /** The title with its chapters, in the model the rest of the app reads. */
    suspend fun details(entry: Entry): Manga {
        val source = ServerMangaSource(entry.source)
        val sid = serverId(entry)
        val m = gql("mutation { fetchManga(input: {id: $sid}) { manga { id sourceId url title thumbnailUrl realUrl author artist description genre status } } }")
            .let { it["fetchManga"]!!.jsonObject["manga"]!!.jsonObject }
        val chapters = gql("mutation { fetchChapters(input: {mangaId: $sid}) { chapters { id url name chapterNumber scanlator uploadDate } } }")
            .let { it["fetchChapters"]!!.jsonObject["chapters"]!!.jsonArray }
            .map {
                val o = it.jsonObject
                val id = o["id"]!!.str()!!
                MangaChapter(
                    id = id.toLong(), title = o["name"]?.str(), number = o["chapterNumber"]?.str()?.toFloatOrNull() ?: 0f, volume = 0,
                    url = o["url"]?.str() ?: id, scanlator = o["scanlator"]?.str(), uploadDate = o["uploadDate"]?.str()?.toLongOrNull() ?: 0L,
                    branch = null, source = source,
                )
            }
        return mangaOf(m, source).copy(chapters = chapters)
    }

    suspend fun pages(chapter: MangaChapter): List<MangaPage> {
        val source = chapter.source
        val d = gql("mutation { fetchChapterPages(input: {chapterId: ${chapter.id}}) { pages } }")
        return d["fetchChapterPages"]!!.jsonObject["pages"]!!.jsonArray.mapIndexed { i, p ->
            MangaPage(id = chapter.id * 10_000 + i, url = absolute(p.str())!!, preview = null, source = source)
        }
    }
}

/** The server's address, its login, and the extensions on it: add a repository, install, update and remove. */
@Composable
internal fun ExtensionsPanel(store: Store, back: () -> Unit) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf(Suwayomi.url) }
    var user by remember { mutableStateOf(Suwayomi.user) }
    var password by remember { mutableStateOf(Suwayomi.password) }
    var repo by remember { mutableStateOf("") }
    val repos = remember { mutableStateListOf<String>() }
    val extensions = remember { mutableStateListOf<ServerExtension>() }
    var text by remember { mutableStateOf("") }
    var installedOnly by remember { mutableStateOf(false) }

    fun run(what: String, block: suspend () -> Unit) {
        scope.launch {
            busy = true
            status = what
            status = try { block(); "" } catch (e: Exception) { e.message ?: "Failed" } finally { busy = false }
        }
    }

    suspend fun reload() {
        repos.clear(); repos.addAll(Suwayomi.repos())
        extensions.clear(); extensions.addAll(Suwayomi.extensions().sortedBy { it.name.lowercase() })
        Suwayomi.loadSources()
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(Modifier.fillMaxHeight().widthIn(max = 960.dp).padding(28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Heading("Extensions")
        }
        EngineCard()
        // Once the engine runs, the extensions and sources are read from it
        // A fresh engine answers the first list with nothing: ask for the repository's list again before showing it
        LaunchedEffect(Engine.state) {
            if (Engine.state != Engine.State.RUNNING) return@LaunchedEffect
            runCatching { reload() }
            if (extensions.isEmpty()) {
                kotlinx.coroutines.delay(2_500)
                runCatching { Suwayomi.refreshExtensions(); reload() }
            }
        }
        var missing by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
        LaunchedEffect(extensions.size, Suwayomi.sources.size) {
            missing = if (Engine.state == Engine.State.RUNNING) runCatching { Suwayomi.missingExtensions(store.entries) }.getOrDefault(emptyMap()) else emptyMap()
        }
        if (missing.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${missing.values.sum()} titles in your library come from ${missing.size} extension${if (missing.size == 1) "" else "s"} that ${if (missing.size == 1) "isn't" else "aren't"} installed here.",
                Modifier.weight(1f),
            )
            Button(enabled = !busy, onClick = { run("Installing ${missing.size} extensions…") { val n = Suwayomi.installMissing(missing.keys); reload(); status = "Installed $n of ${missing.size}" } }) {
                Icon(Icons.Rounded.Download, null, Modifier.padding(end = 6.dp)); Text("Install all ${missing.size}")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Install missing extensions automatically (for titles in your library)", Modifier.weight(1f))
            androidx.compose.material3.Switch(Options["autoext", "on"] == "on", { Options.set("autoext", if (it) "on" else "off") })
        }
        var another by remember { mutableStateOf(Suwayomi.url != "http://127.0.0.1:4567") }
        FilterChip(another, { another = !another }, { Text("Use another server instead") })
        if (another) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(address, { address = it; Suwayomi.url = it }, label = { Text("Server address") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(user, { user = it; Suwayomi.user = it }, label = { Text("User (if set)") }, singleLine = true, modifier = Modifier.weight(0.5f))
            OutlinedTextField(password, { password = it; Suwayomi.password = it }, label = { Text("Password") }, singleLine = true, modifier = Modifier.weight(0.5f))
            OutlinedButton(enabled = !busy, onClick = { run("Connecting…") { status = Suwayomi.check(); reload(); status = "Connected" } }) {
                Icon(Icons.Rounded.Wifi, null, Modifier.padding(end = 6.dp)); Text("Connect")
            }
        }
        if (status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(repo, { repo = it }, label = { Text("Extension repository address") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedButton(enabled = !busy && repo.isNotBlank(), onClick = {
                run("Adding…") { Suwayomi.setRepos((repos + repo.trim()).distinct()); Options.set("repos", Suwayomi.repos().joinToString(" ")); repo = ""; Suwayomi.refreshExtensions(); reload() }
            }) { Icon(Icons.Rounded.Add, null, Modifier.padding(end = 6.dp)); Text("Add") }
            OutlinedButton(enabled = !busy, onClick = { run("Refreshing…") { Suwayomi.refreshExtensions(); reload() } }) {
                Icon(Icons.Rounded.Refresh, null, Modifier.padding(end = 6.dp)); Text("Refresh")
            }
        }
        repos.forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                IconButton(enabled = !busy, onClick = { run("Removing…") { Suwayomi.setRepos(repos - r); Options.set("repos", (repos - r).joinToString(" ")); reload() } }) { Icon(Icons.Rounded.Delete, "Remove repository") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(text, { text = it }, placeholder = { Text("Find an extension") }, singleLine = true)
            FilterChip(installedOnly, { installedOnly = !installedOnly }, { Text("Installed only") })
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(extensions.filter { (!installedOnly || it.installed) && it.name.contains(text, ignoreCase = true) }, key = { it.pkg }) { e ->
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(e.name)
                            Text("${e.lang} · ${e.version}" + if (e.nsfw) " · 18+" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (e.update) OutlinedButton(enabled = !busy, onClick = { run("Updating…") { Suwayomi.change(e.pkg, update = true); reload() } }) { Text("Update") }
                        if (e.installed) {
                            OutlinedButton(enabled = !busy, onClick = { run("Removing…") { Suwayomi.change(e.pkg, uninstall = true); reload() } }) {
                                Icon(Icons.Rounded.Delete, null, Modifier.padding(end = 6.dp)); Text("Remove")
                            }
                        } else {
                            OutlinedButton(enabled = !busy, onClick = { run("Installing…") { Suwayomi.change(e.pkg, install = true); reload() } }) {
                                Icon(Icons.Rounded.Download, null, Modifier.padding(end = 6.dp)); Text("Install")
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

/** The engine in one card: set it up once, then it runs with the app. */
@Composable
private fun EngineCard() {
    val scope = rememberCoroutineScope()
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Extension, null, tint = MaterialTheme.colorScheme.primary)
                Text("Extension engine", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(Engine.summary, color = if (Engine.state == Engine.State.RUNNING) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when (Engine.state) {
                Engine.State.NOT_SET_UP -> {
                    Text(
                        "Extensions run in a built-in engine that starts and stops with this app. Setting it up downloads about ${Engine.DOWNLOAD_MB} MB once, from the Suwayomi project on GitHub.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = { scope.launch { Engine.setUp() } }) { Icon(Icons.Rounded.Download, null, Modifier.padding(end = 6.dp)); Text("Set up extensions") }
                }
                Engine.State.DOWNLOADING -> LinearProgressIndicator(progress = { Engine.progress }, modifier = Modifier.fillMaxWidth())
                Engine.State.STARTING -> LinearProgressIndicator(Modifier.fillMaxWidth())
                Engine.State.STOPPED -> Button(onClick = { scope.launch { Engine.start() } }) { Text("Start") }
                Engine.State.FAILED -> OutlinedButton(onClick = { scope.launch { Engine.setUp() } }) { Icon(Icons.Rounded.Refresh, null, Modifier.padding(end = 6.dp)); Text("Try again") }
                Engine.State.RUNNING -> Text("It runs in the background with this app. Add a repository below and install extensions.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
