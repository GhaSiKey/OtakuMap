package com.gaoshiqi.otakumap.utils

import android.content.Context
import androidx.annotation.StringRes
import com.gaoshiqi.otakumap.R
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Keep the HTTP status for diagnostics, but resolve user-facing text in the current UI locale. */
data class RequestError(@param:StringRes val messageId: Int, val httpCode: Int? = null) {
    fun text(context: Context): String {
        val message = context.getString(messageId)
        return if (httpCode == null) message else {
            context.getString(R.string.request_failed_http, message, httpCode.toString())
        }
    }
}

fun Exception.toRequestError(@StringRes messageId: Int = R.string.load_failed): RequestError {
    if (this is CancellationException) throw this
    val code = (this as? HttpException)?.code()
    val reason = when {
        this is SocketTimeoutException -> R.string.request_timeout
        this is UnknownHostException || this is ConnectException -> R.string.request_unreachable
        code == 403 -> R.string.request_denied
        code == 429 -> R.string.request_rate_limited
        code != null && code in 500..599 -> R.string.request_service_unavailable
        else -> messageId
    }
    return RequestError(reason, code)
}
