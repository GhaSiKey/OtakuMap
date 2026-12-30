package com.gaoshiqi.otakumap.search

import com.gaoshiqi.otakumap.data.api.BangumiService
import com.gaoshiqi.otakumap.data.api.apiHttpClient
import com.gaoshiqi.otakumap.data.api.apiUserAgent
import com.gaoshiqi.otakumap.data.bean.SearchRequest
import com.gaoshiqi.otakumap.search.filter.NsfwOption
import com.gaoshiqi.otakumap.search.filter.RangeCondition
import com.gaoshiqi.otakumap.search.filter.SearchFilterState
import com.gaoshiqi.otakumap.search.filter.SortOption
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.runBlocking
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class SearchContractTest {
    @Test
    fun actualRetrofitRequestKeepsPaginationOutOfBodyAndSeparatesTags() = runBlocking {
        val gson = Gson()
        lateinit var captured: Request
        val client = apiHttpClient.newBuilder().addInterceptor { chain ->
            captured = chain.request()
            val output = """{"data":[{"id":9,"name_cn":"测试"}],"total":21,"limit":10,"offset":20}"""
            Response.Builder().request(captured).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(ResponseBody.create(null, output)).build()
        }.build()
        val service = Retrofit.Builder().baseUrl("https://api.bgm.tv/").client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(BangumiService::class.java)
        val filters = SearchFilterState(
            sort = SortOption.RANK, tags = listOf(" 科幻 ", "太空"), metaTags = listOf("科幻"),
            airDateStart = "2024-02-29", rating = RangeCondition("7.5", "9"), ratingCount = RangeCondition("50"),
            rank = RangeCondition(max = "200"), nsfw = NsfwOption.EXCLUDE
        )
        val response = service.searchSubjectsV2(10, 20, SearchRequest("", filters.sort.apiValue, filters.toSearchFilter()))
        assertEquals("POST", captured.method())
        assertEquals("https://api.bgm.tv/v0/search/subjects?limit=10&offset=20", captured.url().toString())
        assertEquals(apiUserAgent, captured.header("User-Agent"))
        val body = Buffer().also { checkNotNull(captured.body()).writeTo(it) }.readUtf8()
        val expected = """{"keyword":"","sort":"rank","filter":{"type":[2],"tag":["太空"],"meta_tags":["科幻"],
            "air_date":[">=2024-02-29"],"rating":[">=7.5","<=9"],"rating_count":[">=50"],"rank":["<=200"],"nsfw":false}}"""
        assertEquals(gson.fromJson(expected, JsonObject::class.java), gson.fromJson(body, JsonObject::class.java))
        assertEquals("测试", response.data?.single()?.nameCn)
        assertEquals(20, response.offset)
        assertEquals(10, response.limit)
        assertEquals(21, response.total)
    }
}
