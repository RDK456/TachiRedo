package app.tachiredo.track

import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.network.HttpException
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONObject

/** Signs in with the client Kotatsu-Redo registered: MangaBaka decides how long that lasts. */
class MangaBaka(id: Long) : OAuthTracker(id, "MangaBaka") {

    override val authorizeUrl = "$WEB/auth/oauth2/authorize"
    override val tokenUrl = "$WEB/auth/oauth2/token"
    override val clientId = "VZzxpGpiTTcjWfrpkXkevOrdUKEvUVGm"
    override val redirectUri = "kotatsu://mangabaka-auth"
    override val scopes = "library.read library.write offline_access openid profile"

    override suspend fun account(): String {
        val answer = getJson("$API/v1/my/profile")
        val me = answer.optJSONObject("data") ?: answer
        return listOf("preferred_username", "username", "nickname", "name").firstNotNullOfOrNull { me.text(it) }
            ?: name
    }

    override suspend fun search(query: String): List<TrackSearch> {
        val url = "$API/v1/series/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("limit", "20")
            .build()
        val answer = JSONObject(execute(Request.Builder().url(url).build()))
        return answer.optJSONArray("data").objects().mapNotNull { item ->
            val id = item.optLong("id")
            val cover = item.optJSONObject("cover")
            result(
                remoteId = id.takeIf { it > 0 } ?: return@mapNotNull null,
                title = titleOf(item) ?: return@mapNotNull null,
                url = item.text("canonical_url") ?: "$WEB/$id",
                cover = cover?.text("url_template")?.replace("{width}", "480")?.replace("{format}", "webp")
                    ?: cover?.optJSONObject("x250")?.text("x1"),
            )
        }
    }

    private fun titleOf(series: JSONObject) = series.text("title")
        ?: series.optJSONArray("titles").objects().firstNotNullOfOrNull { it.text("title") }
        ?: series.text("romanized_title")

    override suspend fun entry(remoteId: Long): RemoteEntry? {
        val data = try {
            getJson("$API/v1/my/library/$remoteId").optJSONObject("data")
        } catch (e: HttpException) {
            if (e.code != 404) throw e
            null
        } ?: return null
        return RemoteEntry(
            status = STATES.entries.firstOrNull { it.value == data.text("state") }?.key
                ?: if (data.text("state") == "considering") PLAN_TO_READ else READING,
            chapters = data.optDouble("progress_chapter", 0.0).takeIf { !it.isNaN() } ?: 0.0,
            score = (data.optDouble("rating", 0.0).takeIf { !it.isNaN() } ?: 0.0) / 10,
        )
    }

    override suspend fun save(track: Track, isNew: Boolean) {
        val body = JSONObject()
            .put("state", STATES[track.status] ?: "reading")
            .put("is_private", track.private)
        if (track.last_chapter_read > 0) body.put("progress_chapter", track.last_chapter_read.toInt())
        if (track.score > 0) body.put("rating", (track.score * 10).toInt().coerceIn(1, 100))
        send(if (isNew) "POST" else "PUT", "$API/v1/my/library/${track.remote_id}", body)
    }

    override suspend fun libraryTitles(): List<String> {
        val titles = mutableListOf<String>()
        var page = 1
        do {
            val answer = getJson("$API/v2/my/library?page=$page&limit=50&schema=full")
            val rows = answer.optJSONArray("data").objects()
            titles += rows.mapNotNull { row -> row.optJSONObject("series")?.let(::titleOf) }
            val more = rows.isNotEmpty() && answer.optJSONObject("pagination")?.text("next") != null
            page++
        } while (more && page <= MAX_PAGES)
        return titles
    }

    override val supportsPrivateTracking = true

    override fun getLogo() = R.drawable.brand_mangabaka

    private companion object {
        const val WEB = "https://mangabaka.org"
        const val API = "https://api.mangabaka.org"
        const val MAX_PAGES = 100
        val STATES = mapOf(
            READING to "reading",
            COMPLETED to "completed",
            ON_HOLD to "paused",
            DROPPED to "dropped",
            PLAN_TO_READ to "plan_to_read",
            REREADING to "rereading",
        )
    }
}
