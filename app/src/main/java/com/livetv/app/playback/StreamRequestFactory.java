package com.livetv.app.playback;

import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.okhttp.OkHttpDataSource;

import com.livetv.app.data.CookieStore;
import com.livetv.app.model.Channel;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;

/** Builds the HTTP data source for one playback attempt. */
public final class StreamRequestFactory {
    public DataSource.Factory create(Channel channel, String userAgent,
                                     boolean plainHttp) {
        Map<String, String> headers = extraHeadersFor(channel);
        String effectiveUserAgent = userAgent == null || userAgent.isEmpty()
                ? "LiveTV/2 Android" : userAgent;
        if (plainHttp) {
            DefaultHttpDataSource.Factory factory = new DefaultHttpDataSource.Factory()
                    .setUserAgent(effectiveUserAgent)
                    .setConnectTimeoutMs(10000)
                    .setReadTimeoutMs(20000)
                    .setAllowCrossProtocolRedirects(true);
            if (!headers.isEmpty()) {
                factory.setDefaultRequestProperties(headers);
            }
            return factory;
        }

        OkHttpClient client = new OkHttpClient.Builder()
                .cookieJar(CookieStore.getInstance())
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .addInterceptor(chain -> {
                    Request.Builder request = chain.request().newBuilder();
                    for (Map.Entry<String, String> entry : headers.entrySet()) {
                        request.header(entry.getKey(), entry.getValue());
                    }
                    return chain.proceed(request.build());
                })
                .build();
        return new OkHttpDataSource.Factory(client).setUserAgent(effectiveUserAgent);
    }

    private Map<String, String> extraHeadersFor(Channel channel) {
        Map<String, String> headers = new HashMap<>();
        if (channel.headers != null) {
            for (Map.Entry<String, String> entry : channel.headers.entrySet()) {
                if (!"User-Agent".equalsIgnoreCase(entry.getKey())) {
                    headers.put(entry.getKey(), entry.getValue());
                }
            }
        }
        if (channel.referer != null && !channel.referer.trim().isEmpty()
                && !containsHeader(headers, "Referer")) {
            headers.put("Referer", channel.referer.trim());
        }
        return headers;
    }

    private boolean containsHeader(Map<String, String> headers, String wanted) {
        for (String name : headers.keySet()) {
            if (wanted.equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }
}
