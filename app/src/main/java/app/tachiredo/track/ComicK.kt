package app.tachiredo.track

import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.network.HttpException
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/** Signs in with the client Kotatsu-Redo registered: ComicK decides how long that lasts. */
class ComicK(id: Long) : OAuthTracker(id, "ComicK") {

    override val authorizeUrl = "$WEB/api/auth/oauth2/authorize"
    override val tokenUrl = "$WEB/api/auth/oauth2/token"
    override val clientId = "eGUzQOGBVsiLOBuxvaoRUjqxtuMUEosL"
    override val redirectUri = "app.kotatsuredo:/comick-auth"
    override val scopes = "library:read library:write offline_access"
    override val extra = mapOf("resource" to RESOURCE)

    override suspend fun account(): String {
        val me = getJson("$RESOURCE/me")
        return me.text("username") ?: me.text("id") ?: name
    }

    override suspend fun search(query: String): List<TrackSearch> {
        val url = "$API/v1.0/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query.take(100))
            .addQueryParameter("limit", "20")
            .build()
        // Public, so no sign-in is sent
        return JSONArray(execute(Request.Builder().url(url).build())).objects().mapNotNull { item ->
            val hid = item.text("hid") ?: return@mapNotNull null
            val cover = item.optJSONArray("md_covers").objects().firstOrNull()?.text("b2key")
            result(
                remoteId = idOf(hid) ?: return@mapNotNull null,
                title = item.text("title") ?: return@mapNotNull null,
                url = "$WEB/comic/${item.text("slug") ?: hid}",
                cover = cover?.let { "https://meo.comick.pictures/$it" },
            )
        }
    }

    override suspend fun entry(remoteId: Long): RemoteEntry? {
        val data = try {
            getJson("$RESOURCE/me/library/${hidOf(remoteId)}").optJSONObject("data")
        } catch (e: HttpException) {
            if (e.code != 404) throw e
            null
        } ?: return null
        return RemoteEntry(
            // ComicK numbers its statuses as this app does
            status = data.optLong("status", READING).coerceIn(READING, PLAN_TO_READ),
            chapters = data.optJSONObject("progress")?.text("number")?.toDoubleOrNull() ?: 0.0,
            score = data.optDouble("rating", 0.0).takeIf { !it.isNaN() } ?: 0.0,
        )
    }

    override suspend fun save(track: Track, isNew: Boolean) {
        val body = JSONObject()
            .put("status", if (track.status == REREADING) READING else track.status)
        if (track.score > 0) body.put("rating", track.score.toInt().coerceIn(1, 10))
        if (track.last_chapter_read > 0) {
            body.put("progress", JSONObject().put("number", track.last_chapter_read.toInt().toString()))
        }
        send(if (isNew) "PUT" else "PATCH", "$RESOURCE/me/library/${hidOf(track.remote_id)}", body)
    }

    override suspend fun libraryTitles(): List<String> =
        getJson("$RESOURCE/me/library").optJSONArray("data").objects().mapNotNull { it.text("title") }

    override fun getLogo() = R.drawable.brand_comick

    companion object {
        private const val WEB = "https://comick.dev"
        private const val API = "https://api.comick.dev"
        private const val RESOURCE = "$API/integrations/v1"
        private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

        /** ComicK names a title with eight base64 characters, which fit in the number a track is kept under. */
        fun idOf(hid: String): Long? {
            if (hid.length != 8) return null
            return hid.fold(0L) { total, char ->
                val value = ALPHABET.indexOf(char)
                if (value < 0) return null
                (total shl 6) or value.toLong()
            }
        }

        fun hidOf(id: Long) = String(CharArray(8) { ALPHABET[((id ushr (6 * (7 - it))) and 63).toInt()] })
    }
}
