package com.gaoshiqi.otakumap.data.api

import com.gaoshiqi.otakumap.BuildConfig
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

class ApiHttpClientTest {
    @Test
    fun sendsOneVersionedProjectUserAgent() {
        // End the chain before the network, after the production application interceptor.
        val client = apiHttpClient.newBuilder().addInterceptor { chain ->
            val expected = "GhaSiKey/OtakuMap/${BuildConfig.VERSION_NAME} (Android) (https://github.com/GhaSiKey/OtakuMap)"
            assertEquals(listOf(expected), chain.request().headers("User-Agent"))
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(ResponseBody.create(null, "")).build()
        }.build()
        for (host in listOf("api.bgm.tv", "next.bgm.tv", "api.anitabi.cn")) {
            val request = Request.Builder().url("https://$host/").header("User-Agent", "override-me").build()
            client.newCall(request).execute().close()
        }
    }
}
