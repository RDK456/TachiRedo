package eu.kanade.tachiyomi.network

import android.annotation.SuppressLint
import okhttp3.OkHttpClient
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/** Accepts any certificate, so anyone on the network can read and change what goes through. Off unless chosen. */
@SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
internal fun OkHttpClient.Builder.ignoreSslErrors(): OkHttpClient.Builder {
    val trustAll = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
    val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustAll), SecureRandom()) }
    return sslSocketFactory(context.socketFactory, trustAll).hostnameVerifier { _, _ -> true }
}
