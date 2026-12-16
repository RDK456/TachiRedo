package app.tachiredo.doctor

import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** The last place for a picture: a public manga database (AniList), asked under every name the title goes by. */
object WebCover {
    private const val QUERY =
        "query(\$s:String){Page(perPage:6){media(search:\$s,type:MANGA){title{romaji english native} synonyms coverImage{extraLarge large}}}}"

/** A picture for the title known by [names]. */
    suspend fun find(names: List<String>): String? {
        val cover = match(names)?.second?.get("coverImage") as? kotlinx.serialization.json.JsonObject ?: return null
        return (cover["extraLarge"] ?: cover["large"])?.let { (it as? JsonPrimitive)?.contentOrNull }
    }

    /** The other names (romaji, native, synonyms) the database has for the title known by [names]. */
    // Other names of the title. Kept once found, so tracking and recommendations ask the web once per title.
    suspend fun aliases(names: List<String>): List<String> {
        val key = names.firstOrNull()?.let(Replacement::key)?.takeIf { it.isNotEmpty() } ?: return emptyList()
        known[key]?.let { return it }
        return match(names)?.first.orEmpty().also { if (it.isNotEmpty()) known[key] = it }
    }

    // shortcut: kept until the app is closed, move to the database if the lookups show up in use
    private val known = java.util.concurrent.ConcurrentHashMap<String, List<String>>()

    private suspend fun match(names: List<String>): Pair<List<String>, kotlinx.serialization.json.JsonObject>? = withContext(Dispatchers.IO) {
        val client = Injekt.get<NetworkHelper>().client
        for (query in Replacement.queries(names).take(3)) {
            val body = buildJsonObject {
                put("query", JsonPrimitive(QUERY))
                put("variables", buildJsonObject { put("s", JsonPrimitive(query)) })
            }.toString().toRequestBody("application/json".toMediaType())
            val text = runCatching {
                client.newCall(POST("https://graphql.anilist.co", body = body)).execute().use { if (it.isSuccessful) it.body.string() else null }
            }.getOrNull() ?: continue
            val media = runCatching {
                Json.parseToJsonElement(text).jsonObject["data"]?.jsonObject?.get("Page")?.jsonObject?.get("media")?.jsonArray
            }.getOrNull().orEmpty()
            for (m in media) {
                val o = m.jsonObject
                val titles = o["title"]?.jsonObject?.values?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty() +
                    o["synonyms"]?.jsonArray?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
                if (!Replacement.shareName(names, titles)) continue
                return@withContext titles to o
            }
        }
        null
    }
}
