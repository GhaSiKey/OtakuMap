package com.gaoshiqi.otakumap.utils

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.gaoshiqi.otakumap.R
import com.gaoshiqi.otakumap.data.bean.CalendarResponse
import com.gaoshiqi.otakumap.schedule.CalendarState
import com.gaoshiqi.otakumap.schedule.CalendarViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
class RequestRetryTest {
    @get:Rule val instant = InstantTaskExecutorRule()
    private val dispatcher = UnconfinedTestDispatcher()

    @Before fun setup() = Dispatchers.setMain(dispatcher)
    @After fun teardown() = Dispatchers.resetMain()

    @Test
    fun failedCalendarDoesNotRetryOnReattachAndEmptySuccessIsNotAnError() {
        val response = CompletableDeferred<List<CalendarResponse>>()
        var requests = 0
        val model = CalendarViewModel {
            if (++requests == 1) throw UnknownHostException()
            response.await()
        }
        model.ensureLoaded()
        model.ensureLoaded()
        assertEquals(1, requests)
        assertEquals(CalendarState.Error(RequestError(R.string.request_unreachable)), model.state.value)
        model.retry()
        model.retry()
        assertEquals(CalendarState.Loading, model.state.value)
        response.complete(emptyList())
        assertEquals(CalendarState.Success(emptyList()), model.state.value)
        model.retry()
        assertEquals(2, requests)
    }

    @Test
    fun failedAppendRetriesSameOffsetAndPreservesPreviousRows() = runTest(dispatcher) {
        val calls = mutableListOf<Int>()
        val last = CompletableDeferred<Page<Int>>()
        val loader = PageLoader(this, 2) { offset, _ ->
            calls += offset
            when (calls.size) {
                1 -> Page(listOf(1, 2), 4)
                2 -> error("temporary failure")
                else -> last.await()
            }
        }
        loader.refresh()
        loader.loadMore()
        val failed = loader.state.value!!
        assertEquals(listOf(1, 2), failed.data)
        assertEquals(PageState.Operation.APPEND, failed.operation)
        assertEquals(R.string.load_more_failed, failed.error?.messageId)
        loader.loadMore()
        loader.loadMore()
        assertTrue(loader.state.value!!.loading)
        last.complete(Page(listOf(3, 4), 4))
        loader.loadMore()
        assertEquals(listOf(0, 2, 2), calls)
        assertEquals(PageState(listOf(1, 2, 3, 4), PageState.Operation.IDLE), loader.state.value)
    }

    @Test
    fun failedRefreshKeepsRowsAndCannotAccidentallyAppend() = runTest(dispatcher) {
        var count = 0
        val loader = PageLoader(this, 1) { offset, _ ->
            assertEquals(0, offset)
            if (++count == 2) error("refresh")
            Page(listOf(count), 2)
        }
        loader.refresh()
        loader.refresh()
        loader.loadMore()
        assertEquals(listOf(1), loader.state.value!!.data)
        assertEquals(R.string.refresh_failed, loader.state.value!!.error?.messageId)
        loader.refresh()
        assertEquals(listOf(3), loader.state.value!!.data)
    }
}
