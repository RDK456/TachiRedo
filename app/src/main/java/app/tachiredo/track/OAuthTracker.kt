package app.tachiredo.track

import android.util.Base64
import eu.kanade.tachiyomi.network.HttpException
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

/** Sign-in in the browser with PKCE, so that no secret has to be in the app. */
abstract class OAuthTracker(id: Long, name: String) : ExtraTracker(id, name) {

    protected abstract val authorizeUrl: String
    protected abstract val tokenUrl: String
    protected abstract val clientId: String
    protected abstract val redirectUri: String
    protected abstract val scopes: String

    /** Sent along with every request for a token. */
    protected open val extra: Map<String, String> = emptyMap()

    /** The account's name, to show that the sign-in worked. */
    protected abstract suspend fun account(): String

    /** The page to open in the browser. The proof for it is kept: the app may be closed before the answer. */
    fun authUrl(): String {
        val verifier = random()
        trackPreferences.trackToken(this).set(JSONObject().put("verifier", verifier).toString())
        return authorizeUrl.toHttpUrl().newBuilder()
            .addQueryParameter("response_type", "code")
            .addQueryParameter("client_id", clientId)
            .addQueryParameter("redirect_uri", redirectUri)
            .addQueryParameter("scope", scopes)
            .addQueryParameter("state", random())
            .addQueryParameter("code_challenge", challenge(verifier))
            .addQueryParameter("code_challenge_method", "S256")
            .apply { extra.forEach { (key, value) -> addQueryParameter(key, value) } }
            .build()
            .toString()
    }

    override suspend fun login(secret: String) {
        try {
            requestToken(
                "grant_type" to "authorization_code",
                "code" to secret,
                "redirect_uri" to redirectUri,
                "code_verifier" to token().getString("verifier"),
            )
            saveCredentials(account(), "oauth")
        } catch (e: Throwable) {
            logout()
            throw e
        }
    }

    private fun token() = JSONObject(trackPreferences.trackToken(this).get().ifEmpty { "{}" })

    private suspend fun requestToken(vararg fields: Pair<String, String>) {
        val body = FormBody.Builder().add("client_id", clientId)
        (extra + fields).forEach { (key, value) -> body.add(key, value) }
        val answer = JSONObject(execute(Request.Builder().url(tokenUrl).post(body.build()).build()))
        val saved = token().put("access", answer.getString("access_token"))
        // Some services give a new one each time, others keep the first
        answer.text("refresh_token")?.let { saved.put("refresh", it) }
        trackPreferences.trackToken(this).set(saved.toString())
    }

    override suspend fun call(request: Request.Builder): String {
        fun signed() = request.header("Authorization", "Bearer ${token().optString("access")}").build()
        return try {
            execute(signed())
        } catch (e: HttpException) {
            val refresh = token().optString("refresh")
            if (e.code != 401 || refresh.isEmpty()) throw e
            requestToken("grant_type" to "refresh_token", "refresh_token" to refresh)
            execute(signed())
        }
    }

    override fun logout() {
        super.logout()
        trackPreferences.trackToken(this).delete()
    }

    private fun random(): String {
        val bytes = ByteArray(32).also(SecureRandom()::nextBytes)
        return Base64.encodeToString(bytes, FLAGS)
    }

    private fun challenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, FLAGS)
    }

    private companion object {
        const val FLAGS = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    }
}
