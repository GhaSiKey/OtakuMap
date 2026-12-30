package com.gaoshiqi.map

import com.gaoshiqi.map.data.LitePoint
import com.gaoshiqi.room.PointBookmarkStore
import com.gaoshiqi.room.SavedPointEntity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PointBookmarkViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val point = LitePoint("station", null, "Station", "img", "OP", null, listOf(35.0, 139.0), 42, "Title")
    private val messages = mutableListOf<Int>()
    private val store = TestStore()

    @Before fun setup() = Dispatchers.setMain(dispatcher)
    @After fun teardown() = Dispatchers.resetMain()

    @Test
    fun repeatedTapWhilePendingDoesNotBlockADifferentSubject() = runTest(dispatcher) {
        val model = PointBookmarkViewModel(store) { messages.add(it) }
        val states = mutableListOf<PointBookmarks>()
        backgroundScope.launch(dispatcher) { model.observe(listOf(42, 43)).toList(states) }
        assertFalse(states.first().canChange("42_station"))
        assertTrue(states.last().canChange("42_station"))
        model.setSaved(point, true)
        model.setSaved(point, true)
        model.setSaved(point, false)
        assertFalse(states.last().canChange("42_station"))
        assertTrue(states.last().canChange("43_station"))
        model.setSaved(point.copy(subjectId = 43), true)
        assertEquals(listOf("42_station", "43_station"), store.writes.map { it.id })
        assertEquals("OP", store.writes.first().episode)
        assertEquals("", store.writes.first().pointNameCn)
        assertEquals(listOf(35.0, 139.0), store.writes.first().let { listOf(it.lat, it.lng) })
        assertFalse(states.last().isSaved("42_station"))
        store.result.complete(true)
        assertTrue(states.last().pending.isEmpty())
        // Only the database observation controls whether a bookmark appears filled.
        store.ids.value = setOf("42_station")
        assertTrue(states.last().isSaved("42_station"))
        assertFalse(states.last().isSaved("43_station"))
        assertEquals(listOf(R.string.point_saved, R.string.point_saved), messages)
    }

    @Test
    fun failedWriteUnlocksOnlyThatKeyAndAllowsRetry() = runTest(dispatcher) {
        val model = PointBookmarkViewModel(store) { messages.add(it) }
        val states = mutableListOf<PointBookmarks>()
        store.ids.value = setOf("42_station")
        backgroundScope.launch(dispatcher) { model.observe(listOf(42)).toList(states) }
        model.setSaved(point, false)
        store.result.completeExceptionally(IllegalStateException("write failure"))
        assertTrue(states.last().isSaved("42_station"))
        assertTrue(states.last().canChange("42_station"))
        store.result = CompletableDeferred(true)
        model.setSaved(point, false)
        assertEquals(2, store.writes.size)
        assertEquals(listOf(R.string.point_save_failed, R.string.point_unsaved), messages)
    }

    @Test
    fun invalidIdsAndMissingCoordinatesCannotBeSaved() = runTest(dispatcher) {
        val model = PointBookmarkViewModel(store) { messages.add(it) }
        model.setSaved(point.copy(subjectId = 0), true)
        model.setSaved(point.copy(id = " "), true)
        model.setSaved(point.copy(geo = emptyList()), true)
        assertTrue(store.writes.isEmpty())
    }

    @Test
    fun readFailureLeavesSaveDisabledAndDoesNotMasqueradeAsEmptyData() = runTest(dispatcher) {
        store.failRead = true
        val model = PointBookmarkViewModel(store) { messages.add(it) }
        val states = model.observe(listOf(42)).toList()
        assertTrue(states.none { it.canChange("42_station") })
        assertEquals(listOf(R.string.point_read_failed), messages)
    }

    private class TestStore : PointBookmarkStore {
        val writes = mutableListOf<SavedPointEntity>()
        val ids = MutableStateFlow(emptySet<String>())
        var result = CompletableDeferred<Boolean>()
        var failRead = false

        override fun observeSavedIds(subjectIds: List<Int>): Flow<Set<String>> =
            if (failRead) flow { error("read failure") } else ids

        override suspend fun setSaved(point: SavedPointEntity, saved: Boolean): Boolean {
            writes.add(point)
            return result.await()
        }
    }
}
