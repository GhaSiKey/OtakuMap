package com.gaoshiqi.otakumap.schedule

import androidx.core.view.isVisible
import androidx.lifecycle.LifecycleOwner
import androidx.recyclerview.widget.RecyclerView
import com.gaoshiqi.otakumap.schedule.adapter.BangumiAdapter
import com.gaoshiqi.otakumap.widget.LoadingStateView

/** An absent weekday is an empty schedule only after the calendar request succeeded. */
internal fun CalendarViewModel.bindDay(
    owner: LifecycleOwner,
    weekday: Int,
    list: RecyclerView,
    status: LoadingStateView
) {
    val adapter = BangumiAdapter()
    list.adapter = adapter
    state.observe(owner) { result ->
        when (result) {
            CalendarState.Loading -> {
                list.isVisible = false
                status.showLoading()
            }
            is CalendarState.Error -> {
                list.isVisible = false
                status.showError(result.error.text(status.context), onRetry = ::retry)
            }
            is CalendarState.Success -> {
                val items = result.days.firstOrNull { it.weekday?.id == weekday }?.items.orEmpty()
                adapter.setData(items)
                list.isVisible = items.isNotEmpty()
                if (items.isEmpty()) status.showEmpty() else status.hide()
            }
        }
    }
}
