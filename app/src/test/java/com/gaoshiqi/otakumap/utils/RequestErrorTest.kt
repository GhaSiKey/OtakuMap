package com.gaoshiqi.otakumap.utils

import com.gaoshiqi.otakumap.R
import kotlinx.coroutines.CancellationException
import okhttp3.ResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class RequestErrorTest {
    @Test
    fun keepsOnlyHttpStatusAndLocalizedMessageId() {
        val failure = HttpException(Response.error<Unit>(403, ResponseBody.create(null, "blocked")))
        assertEquals(RequestError(R.string.request_denied, 403), failure.toRequestError())
        assertEquals(RequestError(R.string.refresh_failed), Exception("untranslated").toRequestError(R.string.refresh_failed))
    }

    @Test
    fun classifiesCommonFailuresWithoutExposingTheirRawMessages() {
        assertEquals(R.string.request_timeout, java.net.SocketTimeoutException().toRequestError().messageId)
        assertEquals(R.string.request_unreachable, java.net.ConnectException().toRequestError().messageId)
        for ((code, id) in listOf(429 to R.string.request_rate_limited, 520 to R.string.request_service_unavailable)) {
            val e = HttpException(Response.error<Unit>(code, ResponseBody.create(null, "internal details")))
            assertEquals(RequestError(id, code), e.toRequestError())
        }
    }

    @Test(expected = CancellationException::class)
    fun cancellationDoesNotBecomeAUserVisibleError() {
        CancellationException("leaving screen").toRequestError()
    }
}
