package com.gaoshiqi.otakumap.utils

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.gaoshiqi.otakumap.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

data class PageState<T>(
    val data: List<T> = emptyList(),
    val operation: Operation = Operation.REFRESH,
    val error: RequestError? = null
) {
    enum class Operation { REFRESH, APPEND, IDLE }
    val loading: Boolean get() = operation != Operation.IDLE && error == null
}

internal data class Page<T>(val items: List<T>, val total: Int)

/** Keep the last successful page and offset until the requested refresh/append succeeds. */
internal class PageLoader<T>(
    private val scope: CoroutineScope,
    private val limit: Int,
    private val fetch: suspend (offset: Int, limit: Int) -> Page<T>
) {
    private val current = MutableLiveData<PageState<T>>()
    val state: LiveData<PageState<T>> = current
    private var nextOffset = 0
    private var hasMore = false

    fun refresh() = request(PageState.Operation.REFRESH)

    fun loadMore() {
        if (hasMore && current.value?.operation != PageState.Operation.REFRESH) {
            request(PageState.Operation.APPEND)
        }
    }

    private fun request(operation: PageState.Operation) {
        val previous = current.value
        if (previous?.loading == true) return
        val data = previous?.data.orEmpty()
        val append = operation == PageState.Operation.APPEND
        val offset = if (append) nextOffset else 0
        val pending = PageState(data, operation)
        current.value = pending
        scope.launch {
            val page = try {
                fetch(offset, limit)
            } catch (e: Exception) {
                val message = when {
                    append -> R.string.load_more_failed
                    data.isNotEmpty() -> R.string.refresh_failed
                    else -> R.string.load_failed
                }
                current.value = pending.copy(error = e.toRequestError(message))
                return@launch
            }
            nextOffset = offset + limit
            hasMore = page.items.isNotEmpty() && nextOffset < page.total
            current.value = PageState(if (append) data + page.items else page.items, PageState.Operation.IDLE)
        }
    }
}
