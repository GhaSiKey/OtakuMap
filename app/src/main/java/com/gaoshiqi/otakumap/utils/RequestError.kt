package com.gaoshiqi.otakumap.utils

import android.content.Context
import androidx.annotation.StringRes
import com.gaoshiqi.otakumap.R
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException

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
    return RequestError(messageId, (this as? HttpException)?.code())
}
