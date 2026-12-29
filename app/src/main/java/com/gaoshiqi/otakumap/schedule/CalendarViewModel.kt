package com.gaoshiqi.otakumap.schedule

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gaoshiqi.otakumap.data.api.BangumiClient
import com.gaoshiqi.otakumap.data.bean.CalendarResponse
import com.gaoshiqi.otakumap.utils.RequestError
import com.gaoshiqi.otakumap.utils.toRequestError
import kotlinx.coroutines.launch

sealed interface CalendarState {
    data object Loading : CalendarState
    data class Success(val days: List<CalendarResponse>) : CalendarState
    data class Error(val error: RequestError) : CalendarState
}

class CalendarViewModel(
    private val fetch: suspend () -> List<CalendarResponse> = { BangumiClient.instance.getCalendar() }
) : ViewModel() {
    private val _state = MutableLiveData<CalendarState>()
    val state: LiveData<CalendarState> = _state

    // A single request serves all seven tabs. Reattaching a tab must not silently retry an error.
    fun ensureLoaded() {
        if (_state.value == null) load()
    }

    fun retry() {
        if (_state.value is CalendarState.Error) load()
    }

    private fun load() {
        _state.value = CalendarState.Loading
        viewModelScope.launch {
            _state.value = try {
                CalendarState.Success(fetch())
            } catch (e: Exception) {
                CalendarState.Error(e.toRequestError())
            }
        }
    }
}
