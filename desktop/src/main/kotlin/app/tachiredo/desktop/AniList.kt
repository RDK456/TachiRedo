package app.tachiredo.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

data class Hit(val id: Long, val title: String, val cover: String?, val chapters: Int?)

/**
 * AniList from the PC, with the phone app's own client id. AniList sends the token to the phone app's address, which
 * this PC cannot receive, so it is taken from the address the browser ends up on, pasted into the settings page.
 */
object AniList : Tracker {
    override val name = "AniList"
    override val signedIn get() = token != null
    override val usesPassword = false
    override fun authUrl() = AUTH_URL

    override suspend fun signIn(a: String, b: String) {
        check(signIn(a)) { "No token found in that text" }
    }

    private const val CLIENT_ID = "16801"
    const val AUTH_URL = "https://anilist.co/api/v2/oauth/authorize?client_id=$CLIENT_ID&response_type=token"

    private val http = OkHttpClient()
    private val json = Json { ignoreUnknownKeys = true }
    private val file get() = File(Store.dataDir(), "anilist-token.txt")

    /** Kept in a plain file in the user's app data, like the phone keeps it in the app's private storage. */
    var token by mutableStateOf(file.takeIf { it.exists() }?.readText()?.trim()?.ifEmpty { null })
        private set

    /** The token in a pasted address or on its own, or null. */
    fun tokenFrom(text: String): String? =
        Regex("access_token=([^&\\s]+)").find(text)?.groupValues?.get(1)
            ?: text.trim().takeIf { it.length > 40 && it.none(Char::isWhitespace) && !it.contains("://") }

    fun signIn(text: String): Boolean {
        val t = tokenFrom(text) ?: return false
        file.parentFile.mkdirs()
        file.writeText(t)
        token = t
        return true
    }

    override fun signOut() {
        file.delete()
        token = null
    }

    private suspend fun call(query: String, variables: JsonObject = JsonObject(emptyMap())): JsonObject = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("query", query)
            put("variables", variables)
        }.toString().toRequestBody("application/json".toMediaType())
        val request = Request.Builder().url("https://graphql.anilist.co/")
            .header("Authorization", "Bearer ${token ?: error("Not signed in to AniList")}")
            .post(body).build()
        http.newCall(request).execute().use { r ->
            val text = r.body.string()
            val root = json.parseToJsonElement(text).jsonObject
            (root["errors"] as? JsonArray)?.firstOrNull()?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
                ?.let { throw IllegalStateException(if (it.contains("Invalid token")) "AniList token expired, sign in again" else it) }
            check(r.isSuccessful) { "AniList answered ${r.code}" }
            root["data"]!!.jsonObject
        }
    }

    override suspend fun user(): String =
        call("query { Viewer { name } }")["Viewer"]!!.jsonObject["name"]!!.jsonPrimitive.content

    override suspend fun search(text: String): List<Hit> =
        call(
            "query(\$s: String) { Page(perPage: 8) { media(search: \$s, type: MANGA) { id chapters title { userPreferred } coverImage { medium } } } }",
            buildJsonObject { put("s", text) },
        )["Page"]!!.jsonObject["media"]!!.jsonArray.map {
            val m = it.jsonObject
            Hit(
                m["id"]!!.jsonPrimitive.long,
                m["title"]!!.jsonObject["userPreferred"]!!.jsonPrimitive.content,
                m["coverImage"]?.jsonObject?.get("medium")?.jsonPrimitive?.contentOrNull,
                m["chapters"]?.jsonPrimitive?.contentOrNull?.toIntOrNull(),
            )
        }

    /** Reading progress for a title; it is added to the list as "reading" if it was not there. */
    override val canEdit get() = true

    override suspend fun edit(id: Long, status: ListStatus?, score: Int?) {
        call(
            "mutation(\$id: Int, \$s: MediaListStatus, \$r: Int) { SaveMediaListEntry(mediaId: \$id, status: \$s, scoreRaw: \$r) { id } }",
            buildJsonObject {
                put("id", id)
                status?.let { put("s", it.aniList) }
                score?.let { put("r", it * 10) }
            },
        )
    }

    override suspend fun save(id: Long, progress: Int) {
        call(
            "mutation(\$id: Int, \$p: Int) { SaveMediaListEntry(mediaId: \$id, progress: \$p, status: CURRENT) { id } }",
            buildJsonObject {
                put("id", id)
                put("p", progress)
            },
        )
    }
}
