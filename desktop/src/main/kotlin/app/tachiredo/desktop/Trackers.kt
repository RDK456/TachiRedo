package app.tachiredo.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.security.SecureRandom

/** A tracking site this app can sign in to and send reading progress to. */
interface Tracker {
    val name: String
    val signedIn: Boolean

    /** True when sign-in asks for a user name and password, false when it asks for a pasted address. */
    val usesPassword: Boolean

    /** True when sign-in asks for one pasted token (no password, no browser page needed). */
    val tokenOnly: Boolean get() = false

    /** The page to allow access on, for the ones that use one. */
    fun authUrl(): String?

    /** [a] is the pasted address (or token), or the user name; [b] is the password. Throws a readable error. */
    suspend fun signIn(a: String, b: String = "")
    fun signOut()
    suspend fun user(): String
    suspend fun search(text: String): List<Hit>
    suspend fun save(id: Long, progress: Int)

    val canEdit: Boolean get() = false

    /** Sets where the title stands on the list, or the score out of 10; a null is left as it is. */
    suspend fun edit(id: Long, status: ListStatus?, score: Int?): Unit = error("$name cannot do this from the PC")
}

enum class ListStatus(val label: String, val aniList: String, val mal: String, val kitsu: String) {
    READING("Reading", "CURRENT", "reading", "current"),
    COMPLETED("Completed", "COMPLETED", "completed", "completed"),
    ON_HOLD("On hold", "PAUSED", "on_hold", "on_hold"),
    DROPPED("Dropped", "DROPPED", "dropped", "dropped"),
    PLANNED("Plan to read", "PLANNING", "plan_to_read", "planned"),
}

val allTrackers: List<Tracker> get() = listOf(AniList, MyAnimeList, Kitsu, Hardcover)

internal val web = OkHttpClient()
internal val lenient = Json { ignoreUnknownKeys = true }

internal fun JsonElement?.text() = (this as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
internal fun JsonElement?.obj() = this as? JsonObject
internal fun JsonElement?.list() = (this as? JsonArray) ?: JsonArray(emptyList())

/** Access and refresh token, kept in a plain file in the user's app data. */
internal class Tokens(private val name: String) {
    private val file get() = File(Store.dataDir(), "$name-token.txt")
    var access by mutableStateOf<String?>(null)
        private set
    var refresh: String? = null
        private set

    init {
        file.takeIf { it.exists() }?.readLines()?.let {
            access = it.getOrNull(0)?.ifBlank { null }
            refresh = it.getOrNull(1)?.ifBlank { null }
        }
    }

    fun set(access: String?, refresh: String?) {
        this.access = access
        this.refresh = refresh
        if (access == null) {
            file.delete()
        } else {
            file.parentFile.mkdirs()
            file.writeText("$access\n${refresh.orEmpty()}")
        }
    }
}

/** Sends [build] with the access token; on "not allowed" the token is renewed once and the request sent again. */
internal suspend fun authed(tokens: Tokens, renew: suspend () -> Unit, build: (String) -> Request): String =
    withContext(Dispatchers.IO) {
        suspend fun once(): Pair<Int, String> {
            val request = build(tokens.access ?: error("Not signed in"))
            return web.newCall(request).execute().use { it.code to it.body.string() }
        }
        var (code, body) = once()
        if (code == 401 && tokens.refresh != null) {
            renew()
            val again = once()
            code = again.first
            body = again.second
        }
        check(code in 200..299) { if (code == 401) "Sign in again" else "Answered $code: ${body.take(160)}" }
        body
    }

object MyAnimeList : Tracker {
    private const val CLIENT_ID = "2be14959235191ece14eebdc2eea0466"
    private const val OAUTH = "https://myanimelist.net/v1/oauth2"
    private const val API = "https://api.myanimelist.net/v2"
    private val tokens = Tokens("myanimelist")
    private var verifier = ""

    override val name = "MyAnimeList"
    override val signedIn get() = tokens.access != null
    override val usesPassword = false

    override fun authUrl(): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
        val random = SecureRandom()
        verifier = (1..64).map { chars[random.nextInt(chars.length)] }.joinToString("")
        // The same text for both: MyAnimeList only takes the "plain" kind of challenge
        return "$OAUTH/authorize?client_id=$CLIENT_ID&code_challenge=$verifier&response_type=code"
    }

    internal fun codeFrom(text: String) =
        Regex("[?&]code=([^&\\s#]+)").find(text)?.groupValues?.get(1) ?: text.trim().takeIf { it.isNotEmpty() && !it.contains("://") }

    private suspend fun token(form: FormBody) = withContext(Dispatchers.IO) {
        web.newCall(Request.Builder().url("$OAUTH/token").post(form).build()).execute().use { r ->
            check(r.isSuccessful) { "MyAnimeList answered ${r.code}; open the sign-in page again and use the new address" }
            val json = lenient.parseToJsonElement(r.body.string()).jsonObject
            tokens.set(json["access_token"].text(), json["refresh_token"].text())
        }
    }

    override suspend fun signIn(a: String, b: String) {
        check(verifier.isNotEmpty()) { "Open the sign-in page first" }
        val code = codeFrom(a) ?: error("No code found in that text")
        token(
            FormBody.Builder().add("client_id", CLIENT_ID).add("code", code).add("code_verifier", verifier)
                .add("grant_type", "authorization_code").build(),
        )
    }

    override fun signOut() = tokens.set(null, null)

    private suspend fun call(build: (String) -> Request) = authed(tokens, {
        token(FormBody.Builder().add("client_id", CLIENT_ID).add("refresh_token", tokens.refresh!!).add("grant_type", "refresh_token").build())
    }, build)

    private fun Request.Builder.auth(t: String) = header("Authorization", "Bearer $t")

    override suspend fun user() =
        lenient.parseToJsonElement(call { Request.Builder().url("$API/users/@me").auth(it).build() }).jsonObject["name"].text() ?: "?"

    override suspend fun search(text: String): List<Hit> {
        val url = "$API/manga".toHttpUrl().newBuilder().addQueryParameter("q", text.take(64))
            .addQueryParameter("limit", "8").addQueryParameter("fields", "num_chapters").build()
        return lenient.parseToJsonElement(call { Request.Builder().url(url).auth(it).build() }).jsonObject["data"].list().map {
            val node = it.jsonObject["node"]!!.jsonObject
            Hit(
                node["id"].text()!!.toLong(), node["title"].text().orEmpty(),
                node["main_picture"].obj()?.get("medium").text(), node["num_chapters"].text()?.toIntOrNull()?.takeIf { n -> n > 0 },
            )
        }
    }

    override val canEdit get() = true

    override suspend fun edit(id: Long, status: ListStatus?, score: Int?) {
        val form = FormBody.Builder()
        status?.let { form.add("status", it.mal) }
        score?.let { form.add("score", it.toString()) }
        call { Request.Builder().url("$API/manga/$id/my_list_status").auth(it).put(form.build()).build() }
    }

    override suspend fun save(id: Long, progress: Int) {
        call {
            Request.Builder().url("$API/manga/$id/my_list_status").auth(it)
                .put(FormBody.Builder().add("status", "reading").add("num_chapters_read", progress.toString()).build()).build()
        }
    }
}

object Kitsu : Tracker {
    // Kitsu's public app credentials, the same ones the phone app and other open-source clients use
    private const val CLIENT_ID = "dd031b32d2f56c990b1425efe6c42ad847e7fe3ab46bf1299f05ecd856bdb7dd"
    private const val CLIENT_SECRET = "54d7307928f63414defd96399fc31ba847961ceaecef3a5fd93144e960c0e151"
    private const val API = "https://kitsu.app/api/edge"
    private val tokens = Tokens("kitsu")
    private val vnd = "application/vnd.api+json".toMediaType()

    override val name = "Kitsu"
    override val signedIn get() = tokens.access != null
    override val usesPassword = true
    override fun authUrl(): String? = null

    private suspend fun token(form: FormBody) = withContext(Dispatchers.IO) {
        web.newCall(Request.Builder().url("https://kitsu.app/api/oauth/token").post(form).build()).execute().use { r ->
            check(r.isSuccessful) { if (r.code == 400 || r.code == 401) "Wrong user name or password" else "Kitsu answered ${r.code}" }
            val json = lenient.parseToJsonElement(r.body.string()).jsonObject
            tokens.set(json["access_token"].text(), json["refresh_token"].text())
        }
    }

    override suspend fun signIn(a: String, b: String) = token(
        FormBody.Builder().add("grant_type", "password").add("username", a).add("password", b)
            .add("client_id", CLIENT_ID).add("client_secret", CLIENT_SECRET).build(),
    )

    override fun signOut() = tokens.set(null, null)

    private suspend fun call(build: (String) -> Request) = authed(tokens, {
        token(
            FormBody.Builder().add("grant_type", "refresh_token").add("refresh_token", tokens.refresh!!)
                .add("client_id", CLIENT_ID).add("client_secret", CLIENT_SECRET).build(),
        )
    }, build)

    private fun Request.Builder.auth(t: String) = header("Authorization", "Bearer $t").header("Accept", "application/vnd.api+json")

    private suspend fun me() = lenient.parseToJsonElement(
        call { Request.Builder().url("$API/users?filter[self]=true").auth(it).build() },
    ).jsonObject["data"].list().first().jsonObject

    override suspend fun user() = me()["attributes"].obj()?.get("name").text() ?: "?"

    override suspend fun search(text: String): List<Hit> {
        val url = "$API/manga".toHttpUrl().newBuilder().addQueryParameter("filter[text]", text)
            .addQueryParameter("page[limit]", "8").build()
        return lenient.parseToJsonElement(call { Request.Builder().url(url).auth(it).build() }).jsonObject["data"].list().map {
            val o = it.jsonObject
            val a = o["attributes"]!!.jsonObject
            Hit(o["id"].text()!!.toLong(), a["canonicalTitle"].text().orEmpty(), a["posterImage"].obj()?.get("small").text(), a["chapterCount"].text()?.toIntOrNull())
        }
    }

    override val canEdit get() = true

    override suspend fun edit(id: Long, status: ListStatus?, score: Int?) {
        val url = "$API/library-entries".toHttpUrl().newBuilder().addQueryParameter("filter[manga_id]", id.toString())
            .addQueryParameter("filter[user_id]", me()["id"].text()!!).build()
        val entry = lenient.parseToJsonElement(call { Request.Builder().url(url).auth(it).build() }).jsonObject["data"].list().firstOrNull()
            ?: error("Read a chapter first, so that the title is on your Kitsu list")
        val body = buildJsonObject {
            putJsonObject("data") {
                put("type", "libraryEntries")
                put("id", entry.jsonObject["id"].text()!!)
                putJsonObject("attributes") {
                    status?.let { put("status", it.kitsu) }
                    score?.let { if (it > 0) put("ratingTwenty", it * 2) }
                }
            }
        }.toString().toRequestBody(vnd)
        call { Request.Builder().url("$API/library-entries/${entry.jsonObject["id"].text()}").auth(it).patch(body).build() }
    }

    override suspend fun save(id: Long, progress: Int) {
        val userId = me()["id"].text()!!
        val url = "$API/library-entries".toHttpUrl().newBuilder().addQueryParameter("filter[manga_id]", id.toString())
            .addQueryParameter("filter[user_id]", userId).build()
        val entry = lenient.parseToJsonElement(call { Request.Builder().url(url).auth(it).build() }).jsonObject["data"].list().firstOrNull()
        if (entry != null) {
            val body = buildJsonObject {
                putJsonObject("data") {
                    put("type", "libraryEntries")
                    put("id", entry.jsonObject["id"].text()!!)
                    putJsonObject("attributes") {
                        put("progress", progress)
                        put("status", "current")
                    }
                }
            }.toString().toRequestBody(vnd)
            call { Request.Builder().url("$API/library-entries/${entry.jsonObject["id"].text()}").auth(it).patch(body).build() }
        } else {
            val body = buildJsonObject {
                putJsonObject("data") {
                    put("type", "libraryEntries")
                    putJsonObject("attributes") {
                        put("progress", progress)
                        put("status", "current")
                    }
                    putJsonObject("relationships") {
                        putJsonObject("user") { putJsonObject("data") { put("id", userId); put("type", "users") } }
                        putJsonObject("media") { putJsonObject("data") { put("id", id.toString()); put("type", "manga") } }
                    }
                }
            }.toString().toRequestBody(vnd)
            call { Request.Builder().url("$API/library-entries").auth(it).post(body).build() }
        }
    }
}

/** Books and novels. Signed in with the token from the account's API page; only the reading status is sent. */
object Hardcover : Tracker {
    private const val API = "https://api.hardcover.app/v1/graphql"
    private val tokens = Tokens("hardcover")
    private val json = "application/json; charset=utf-8".toMediaType()

    override val name = "Hardcover"
    override val signedIn get() = tokens.access != null
    override val usesPassword = false
    override val tokenOnly = true
    override fun authUrl(): String = "https://hardcover.app/account/api"

    override fun signOut() = tokens.set(null, null)

    private suspend fun query(text: String, variables: JsonObject = JsonObject(emptyMap())): JsonObject {
        val body = buildJsonObject { put("query", text); put("variables", variables) }.toString().toRequestBody(json)
        val reply = lenient.parseToJsonElement(authed(tokens, {}) { Request.Builder().url(API).header("Authorization", "Bearer $it").post(body).build() }).jsonObject
        reply["errors"].list().firstOrNull()?.jsonObject?.get("message").text()?.let { error(it) }
        return reply["data"].obj() ?: JsonObject(emptyMap())
    }

    override suspend fun signIn(a: String, b: String) {
        tokens.set(a.trim().removePrefix("Bearer ").trim(), null)
        runCatching { user() }.onFailure { tokens.set(null, null); throw it }
    }

    override suspend fun user(): String {
        val me = query("query { me { username } }")["me"]
        return (me as? JsonArray)?.firstOrNull()?.obj()?.get("username").text() ?: me.obj()?.get("username").text() ?: "?"
    }

    override suspend fun search(text: String): List<Hit> {
        val data = query(
            "query(\$q: String!) { search(query: \$q, query_type: \"Book\", per_page: 8) { results } }",
            buildJsonObject { put("q", text) },
        )
        return data["search"].obj()?.get("results").obj()?.get("hits").list().mapNotNull {
            val book = it.obj()?.get("document").obj() ?: return@mapNotNull null
            Hit(book["id"].text()?.toLongOrNull() ?: return@mapNotNull null, book["title"].text().orEmpty(), book["image"].obj()?.get("url").text(), null)
        }
    }

    override suspend fun save(id: Long, progress: Int) {
        // Pages, not chapters, are counted there: only the status goes, as "currently reading"
        val existing = (query("query { me { user_books(where: { book_id: { _eq: $id } }, limit: 1) { id } } }")["me"].let { m ->
            (m as? JsonArray)?.firstOrNull()?.obj() ?: m.obj()
        })?.get("user_books").list().firstOrNull()?.obj()?.get("id").text()?.toLongOrNull()
        if (existing == null) {
            query("mutation(\$o: UserBookCreateInput!) { insert_user_book(object: \$o) { error } }", buildJsonObject { putJsonObject("o") { put("book_id", id); put("status_id", 2) } })
        }
    }
}
