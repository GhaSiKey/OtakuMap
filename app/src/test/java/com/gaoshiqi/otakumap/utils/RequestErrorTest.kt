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
        assertEquals(RequestError(R.string.load_failed, 403), failure.toRequestError())
        assertEquals(RequestError(R.string.refresh_failed), Exception("untranslated").toRequestError(R.string.refresh_failed))
    }

    @Test(expected = CancellationException::class)
    fun cancellationDoesNotBecomeAUserVisibleError() {
        CancellationException("leaving screen").toRequestError()
    }
}
