package app.tachiredo.track

import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Books and novels. Signed in with the token from the account's API page. Hardcover counts pages rather than
 * chapters, so only the status and the score go there.
 */
class Hardcover(id: Long) : ExtraTracker(id, "Hardcover") {

    override suspend fun login(secret: String) {
        saveCredentials("token", secret.trim().removePrefix("Bearer ").trim())
        try {
            saveCredentials(me("username").text("username") ?: name, getPassword())
        } catch (e: Throwable) {
            logout()
            throw e
        }
    }

    override suspend fun call(request: Request.Builder) =
        execute(request.header("Authorization", "Bearer ${getPassword()}").build())

    private suspend fun query(query: String, variables: JSONObject = JSONObject()): JSONObject {
        val body = JSONObject().put("query", query).put("variables", variables)
        val answer = JSONObject(call(Request.Builder().url(API).post(body.toString().toRequestBody(JSON))))
        answer.optJSONArray("errors")?.optJSONObject(0)?.let { error(it.optString("message", "Hardcover error")) }
        return answer.getJSONObject("data")
    }

    private suspend fun me(fields: String): JSONObject {
        val data = query("query { me { $fields } }")
        return data.optJSONArray("me")?.optJSONObject(0) ?: data.getJSONObject("me")
    }

    override suspend fun search(query: String): List<TrackSearch> {
        val data = query(
            "query Search(\$q: String!) { search(query: \$q, query_type: \"Book\", per_page: 20) { results } }",
            JSONObject().put("q", query),
        )
        val results = data.getJSONObject("search").optJSONObject("results")
        return results?.optJSONArray("hits").objects().mapNotNull { hit ->
            val book = hit.optJSONObject("document") ?: return@mapNotNull null
            val id = book.optString("id").toLongOrNull() ?: return@mapNotNull null
            result(
                remoteId = id,
                title = book.text("title") ?: return@mapNotNull null,
                url = "$WEB/books/${book.text("slug") ?: id}",
                cover = book.optJSONObject("image")?.text("url"),
            )
        }
    }

    private suspend fun userBook(bookId: Long): JSONObject? =
        me("user_books(where: { book_id: { _eq: $bookId } }, limit: 1) { id status_id rating }")
            .optJSONArray("user_books")?.optJSONObject(0)

    override suspend fun entry(remoteId: Long): RemoteEntry? {
        val book = userBook(remoteId) ?: return null
        return RemoteEntry(
            status = STATUSES.entries.firstOrNull { it.value == book.optInt("status_id") }?.key ?: READING,
            chapters = 0.0,
            score = (book.optDouble("rating", 0.0).takeIf { !it.isNaN() } ?: 0.0) * 2,
        )
    }

    override suspend fun save(track: Track, isNew: Boolean) {
        val fields = JSONObject().put("status_id", STATUSES[track.status] ?: 2)
        if (track.score > 0) fields.put("rating", track.score / 2)
        val answer = if (isNew) {
            query(
                "mutation Add(\$object: UserBookCreateInput!) { insert_user_book(object: \$object) { error } }",
                JSONObject().put("object", fields.put("book_id", track.remote_id)),
            ).getJSONObject("insert_user_book")
        } else {
            val id = userBook(track.remote_id)?.getLong("id") ?: return save(track, isNew = true)
            query(
                "mutation Change(\$id: Int!, \$object: UserBookUpdateInput!) " +
                    "{ update_user_book(id: \$id, object: \$object) { error } }",
                JSONObject().put("id", id).put("object", fields),
            ).getJSONObject("update_user_book")
        }
        answer.text("error")?.let { error(it) }
    }

    override suspend fun libraryTitles(): List<String> =
        me("user_books(limit: 500) { book { title } }").optJSONArray("user_books").objects()
            .mapNotNull { it.optJSONObject("book")?.text("title") }

    override fun getLogo() = R.drawable.brand_hardcover

    private companion object {
        const val WEB = "https://hardcover.app"
        const val API = "https://api.hardcover.app/v1/graphql"
        val JSON = "application/json; charset=utf-8".toMediaType()

        // Rereading is "currently reading" there
        val STATUSES = mapOf(
            READING to 2,
            COMPLETED to 3,
            ON_HOLD to 4,
            DROPPED to 5,
            PLAN_TO_READ to 1,
            REREADING to 2,
        )
    }
}
