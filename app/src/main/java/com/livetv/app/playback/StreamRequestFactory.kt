package com.livetv.app.playback

import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.livetv.app.data.CookieStore
import com.livetv.app.model.Channel
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Builds the HTTP data source for one playback attempt. */
object StreamRequestFactory {
    fun create(channel: Channel, userAgent: String, plainHttp: Boolean): DataSource.Factory {
        val headers = extraHeadersFor(channel)
        val effectiveUserAgent = if (userAgent.isNullOrEmpty()) "LiveTV/2 Android" else userAgent
        return if (plainHttp) {
            val factory = DefaultHttpDataSource.Factory()
                .setUserAgent(effectiveUserAgent)
                .setConnectTimeoutMs(10000)
                .setReadTimeoutMs(20000)
                .setAllowCrossProtocolRedirects(true)
            if (headers.isNotEmpty()) factory.setDefaultRequestProperties(headers)
            factory
        } else {
            val client = OkHttpClient.Builder()
                .cookieJar(CookieStore.getInstance())
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .addInterceptor { chain ->
                    val request = chain.request().newBuilder()
                    for ((key, value) in headers) {
                        request.header(key, value)
                    }
                    chain.proceed(request.build())
                }
                .build()
            OkHttpDataSource.Factory(client).setUserAgent(effectiveUserAgent)
        }
    }

    private fun extraHeadersFor(channel: Channel): Map<String, String> {
        val headers = mutableMapOf<String, String>()
        if (channel.userAgent.isNotEmpty()) {
            headers["User-Agent"] = channel.userAgent
        }
        if (channel.referer.isNotEmpty()) {
            headers["Referer"] = channel.referer
        }
        headers.putAll(channel.headers)
        return headers
    }
}
