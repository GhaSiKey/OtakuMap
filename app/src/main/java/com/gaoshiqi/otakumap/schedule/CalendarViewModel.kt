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

/**
 * Created by gaoshiqi
 * on 2025/5/30 11:43
 * email: gaoshiqi@bilibili.com
 */
class CalendarViewModel: ViewModel() {

    private val _calendarData = MutableLiveData<List<CalendarResponse>>(emptyList())
    val calendarData: LiveData<List<CalendarResponse>> = _calendarData

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _errorMessage = MutableLiveData<RequestError?>(null)
    val errorMessage: LiveData<RequestError?> = _errorMessage

    fun loadCalendarData() {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null

            try {
                val data = BangumiClient.instance.getCalendar()
                _calendarData.value = data
            } catch (e: Exception) {
                _errorMessage.value = e.toRequestError()
            } finally {
                _isLoading.value = false
            }
        }
    }
}