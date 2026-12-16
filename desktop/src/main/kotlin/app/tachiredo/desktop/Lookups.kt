package app.tachiredo.desktop

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.net.HttpURLConnection
import java.net.URL

/** Questions about a title that public databases answer. Every call blocks: run it off the main thread. */
internal object Lookups {
    data class Character(val name: String, val role: String, val image: String?)

    private fun JsonElement?.at(key: String): JsonElement? = (this as? JsonObject)?.get(key)
    private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.contentOrNull

    private fun call(url: String, body: String? = null): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 15_000
        try {
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            if (c.responseCode == 404) return "{}"
            check(c.responseCode in 200..299) { "${URL(url).host} answered ${c.responseCode}" }
            return c.inputStream.bufferedReader().readText()
        } finally {
            c.disconnect()
        }
    }

    fun parseCharacters(json: String): List<Character> {
        val edges = Json.parseToJsonElement(json).at("data").at("Media").at("characters").at("edges") ?: return emptyList()
        if (edges !is kotlinx.serialization.json.JsonArray) return emptyList()
        return edges.jsonArray.mapNotNull { e ->
            val name = e.at("node").at("name").at("full").text() ?: return@mapNotNull null
            val role = e.at("role").text().orEmpty().lowercase().replaceFirstChar { it.uppercase() }
            Character(name, role, e.at("node").at("image").at("medium").text())
        }
    }

    /** Names, faces and whether they are main characters. Nothing about what happens to them. */
    fun characters(title: String): List<Character> {
        val body = buildJsonObject {
            put("query", "query(${'$'}s:String){Media(search:${'$'}s,type:MANGA){characters(sort:[ROLE,RELEVANCE],perPage:25){edges{role node{name{full} image{medium}}}}}}")
            putJsonObject("variables") { put("s", title) }
        }
        return parseCharacters(call("https://graphql.anilist.co", body.toString()))
    }

    fun parseAnime(json: String): String? {
        val series = Json.parseToJsonElement(json)
        val end = series.at("anime").at("end").text()?.takeIf { it.isNotBlank() } ?: return null
        val start = series.at("anime").at("start").text()?.takeIf { it.isNotBlank() }
        val name = series.at("title").text().orEmpty()
        return listOfNotNull(name.takeIf { it.isNotEmpty() }, start?.let { "Anime starts: $it" }, "Anime ends: $end").joinToString("\n")
    }

    fun animeEnd(title: String): String {
        val found = Json.parseToJsonElement(
            call("https://api.mangaupdates.com/v1/series/search", buildJsonObject { put("search", title) }.toString()),
        ).at("results") as? kotlinx.serialization.json.JsonArray
        found.orEmpty().take(3).forEach { result ->
            val id = result.at("record").at("series_id").text() ?: return@forEach
            parseAnime(call("https://api.mangaupdates.com/v1/series/$id"))?.let { return it }
        }
        return "MangaUpdates has no anime chapters listed for this title."
    }
}
