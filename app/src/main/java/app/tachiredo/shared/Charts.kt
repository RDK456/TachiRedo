package app.tachiredo.shared

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.time.LocalDate

/** Manga, manhwa and manhua charts for Home, from AniList. Compiled into both the phone and the PC app. */
object Charts {

    class Title(val name: String, val cover: String)

    enum class Kind(val label: String, val country: String) { MANGA("Manga", "JP"), MANHWA("Manhwa", "KR"), MANHUA("Manhua", "CN") }

    enum class Shelf(val label: String, internal val query: String) {
        TRENDING("Trending", "sort:TRENDING_DESC"),
        POPULAR("Most popular", "sort:POPULARITY_DESC"),
        MAINSTREAM("Mainstream", "sort:TRENDING_DESC,popularity_greater:20000"),
        TOP("Top rated", "sort:SCORE_DESC,popularity_greater:1000"),
        NEW("New", "sort:POPULARITY_DESC"),
        ONGOING("Ongoing", "sort:POPULARITY_DESC,status:RELEASING"),
        COMPLETED("Completed", "sort:POPULARITY_DESC,status:FINISHED"),
        UNDERGROUND("Underground", "sort:SCORE_DESC,popularity_greater:300,popularity_lesser:5000"),
    }

    private const val FRESH_MS = 12 * 60 * 60 * 1000L

    private fun file(dir: File, kind: Kind, shelf: Shelf) = File(dir, "${kind.name}-${shelf.name}.json".lowercase())

    /** The chart as it was last fetched, however old, so Home has something to show at once. */
    fun kept(dir: File, kind: Kind, shelf: Shelf): List<Title> =
        runCatching { parse(file(dir, kind, shelf).readText()) }.getOrDefault(emptyList())

    fun isFresh(dir: File, kind: Kind, shelf: Shelf) = System.currentTimeMillis() - file(dir, kind, shelf).lastModified() < FRESH_MS

    /** Blocking. AniList allows some 30 questions a minute, so a shelf is asked for only when it is looked at. */
    @Throws(IOException::class)
    fun fetch(client: OkHttpClient, dir: File, kind: Kind, shelf: Shelf): List<Title> {
        val body = question(kind, shelf, LocalDate.now()).toRequestBody("application/json".toMediaType())
        val text = client.newCall(Request.Builder().url("https://graphql.anilist.co").post(body).build()).execute().use {
            if (!it.isSuccessful) throw IOException("AniList answered ${it.code}")
            it.body.string()
        }
        val found = runCatching { parse(text) }.getOrElse { throw IOException("AniList sent something unreadable", it) }
        if (found.isNotEmpty()) {
            dir.mkdirs()
            file(dir, kind, shelf).writeText(text)
        }
        return found
    }

    internal fun question(kind: Kind, shelf: Shelf, today: LocalDate): String {
        // New: begun within the last twelve months
        val since = if (shelf == Shelf.NEW) ",startDate_greater:${today.minusYears(1).toString().replace("-", "")}" else ""
        return """{"query":"{Page(perPage:50){media(type:MANGA,format_not:NOVEL,isAdult:false,countryOfOrigin:${kind.country},""" +
            shelf.query + since + """){title{english romaji} coverImage{large}}}}"}"""
    }

    /** English names first: that is how most sources list a title. */
    fun parse(body: String): List<Title> =
        Json.parseToJsonElement(body).jsonObject["data"]!!.jsonObject["Page"]!!.jsonObject["media"]!!.jsonArray.mapNotNull { m ->
            val title = m.jsonObject["title"] as? JsonObject
            val name = title?.get("english").text() ?: title?.get("romaji").text() ?: return@mapNotNull null
            val cover = (m.jsonObject["coverImage"] as? JsonObject)?.get("large").text() ?: return@mapNotNull null
            Title(name, cover)
        }.distinctBy { it.cover }

    private fun JsonElement?.text() = this?.takeIf { it != JsonNull }?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
}
