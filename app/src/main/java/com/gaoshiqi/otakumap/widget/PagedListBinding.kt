package com.gaoshiqi.otakumap.widget

import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.gaoshiqi.otakumap.databinding.LayoutRequestRetryBinding
import com.gaoshiqi.otakumap.utils.PageState

/** First-page failures replace the spinner. Later failures keep existing rows and a persistent action. */
internal fun <T> bindPagedList(
    owner: LifecycleOwner,
    state: LiveData<PageState<T>>,
    list: RecyclerView,
    adapter: ListAdapter<T, *>,
    swipe: SwipeRefreshLayout,
    status: LoadingStateView,
    retryBar: LayoutRequestRetryBinding,
    refresh: () -> Unit,
    loadMore: () -> Unit
) {
    list.adapter = adapter
    swipe.setOnRefreshListener(refresh)
    list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
            if (state.value?.operation != PageState.Operation.IDLE || adapter.itemCount == 0) return
            val manager = list.layoutManager as LinearLayoutManager
            if (manager.findLastVisibleItemPosition() >= adapter.itemCount - 5) loadMore()
        }
    })
    state.observe(owner) { page ->
        val populated = page.data.isNotEmpty()
        val appending = page.operation == PageState.Operation.APPEND
        swipe.isVisible = populated
        swipe.isRefreshing = populated && page.loading && !appending
        swipe.isEnabled = !appending || !page.loading
        retryBar.hideRetry()
        // No backing list until the first real page; avoid diffing an empty loading placeholder.
        adapter.submitList(page.data.takeIf { populated })
        when {
            populated -> {
                status.hide()
                page.error?.let { retryBar.showRetry(it, if (appending) loadMore else refresh) }
            }
            page.error != null -> status.showError(page.error.text(list.context), onRetry = refresh)
            page.loading -> status.showLoading()
            else -> status.showEmpty(onAction = refresh)
        }
    }
}
