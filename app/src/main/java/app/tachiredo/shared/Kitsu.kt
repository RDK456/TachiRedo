package app.tachiredo.shared

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/** The most followed manga, manhwa and manhua on Kitsu. Compiled into both the phone and the PC app. */
object Kitsu {

    class Title(val name: String, val cover: String)

    val KINDS = listOf("manga", "manhwa", "manhua")

    private val kept = java.util.concurrent.ConcurrentHashMap<String, List<Title>>()

    /** Blocking. [genre] narrows the list to the reader's taste; without a match the whole list is used. */
    fun popular(client: OkHttpClient, kind: String, genre: String?): List<Title> = kept["$kind/$genre"] ?: run {
        val slug = genre?.trim()?.lowercase()?.replace(' ', '-')?.filter { it.isLetterOrDigit() || it == '-' }
        val found = slug?.takeIf { it.isNotEmpty() }?.let { ask(client, kind, "&filter%5Bcategories%5D=$it") }.orEmpty()
        found.ifEmpty { ask(client, kind, "") }.also { if (it.isNotEmpty()) kept["$kind/$genre"] = it }
    }

    private fun ask(client: OkHttpClient, kind: String, extra: String): List<Title> {
        val url = "https://kitsu.io/api/edge/manga?filter%5Bsubtype%5D=$kind$extra&sort=-userCount" +
            "&page%5Blimit%5D=20&fields%5Bmanga%5D=canonicalTitle,posterImage,ageRating"
        return client.newCall(Request.Builder().url(url).header("Accept", "application/vnd.api+json").build())
            .execute().use { if (it.isSuccessful) parse(it.body.string()) else emptyList() }
    }

    /** 18+ entries are left out. */
    fun parse(body: String): List<Title> =
        Json.parseToJsonElement(body).jsonObject["data"]?.jsonArray.orEmpty().mapNotNull { entry ->
            val a = entry.jsonObject["attributes"]?.jsonObject ?: return@mapNotNull null
            if (a["ageRating"]?.takeIf { it != JsonNull }?.jsonPrimitive?.content == "R18") return@mapNotNull null
            val name = a["canonicalTitle"]?.takeIf { it != JsonNull }?.jsonPrimitive?.content ?: return@mapNotNull null
            val images = a["posterImage"]?.takeIf { it != JsonNull }?.jsonObject ?: return@mapNotNull null
            val cover = images["small"]?.takeIf { it != JsonNull }?.jsonPrimitive?.content ?: return@mapNotNull null
            Title(name, cover)
        }
}
