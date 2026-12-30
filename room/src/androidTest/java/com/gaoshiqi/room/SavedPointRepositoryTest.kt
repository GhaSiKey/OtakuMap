package com.gaoshiqi.room

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executor

@RunWith(AndroidJUnit4::class)
class SavedPointRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val queries = ConcurrentLinkedQueue<String>()
    private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .setQueryCallback({ sql, _ -> queries.add(sql) }, Executor { it.run() })
        .build()
    private val source = SavedPointRepository(database.savedPointDao())
    private val point = SavedPointEntity(
        "42_A", 42, "Title", "cover", "A", "Station", "车站", "image",
        35.0, 139.0, "1", "60", 123L
    )

    @After fun close() = database.close()

    @Test
    fun duplicateSaveDoesNotReplaceMetadataAndDeleteIsIdempotent() = runBlocking {
        assertTrue(source.setSaved(point, true))
        assertFalse(source.setSaved(point.copy(subjectName = "", savedTime = 987), true))
        assertEquals(listOf(point), source.allSavedPoints.first())
        assertTrue(source.setSaved(point, false))
        assertFalse(source.setSaved(point, false))
        assertTrue(source.allSavedPoints.first().isEmpty())
    }

    @Test
    fun oneProjectedQueryForHundredPointsAndUpdatesFromOtherWriter() = runBlocking {
        val other = SavedPointRepository(database.savedPointDao())
        repeat(100) { i ->
            other.setSaved(point.copy(id = "42_$i", pointId = i.toString()), true)
        }
        val differentSubject = point.copy(id = "43_A", subjectId = 43)
        other.setSaved(differentSubject, true)
        val emissions = Channel<Set<String>>(Channel.UNLIMITED)
        val observer = launch {
            source.observeSavedIds(List(100) { 42 }).collect { emissions.send(it) }
        }
        try {
            val first = withTimeout(5000) { emissions.receive() }
            assertEquals((0..99).map { "42_$it" }.toSet(), first)
            val selects = queries.filter { it.startsWith("SELECT id FROM saved_points", ignoreCase = true) }
            assertEquals(1, selects.size)
            assertEquals(1, selects.single().count { it == '?' })
            other.setSaved(point, true)
            assertEquals(first + point.id, withTimeout(5000) { emissions.receive() })
            other.setSaved(point, false)
            assertEquals(first, withTimeout(5000) { emissions.receive() })
            assertEquals(first + differentSubject.id, source.observeSavedIds(listOf(42, 43)).first())
            assertEquals(emptySet<String>(), source.observeSavedIds(listOf(0, -1)).first())
        } finally {
            observer.cancel()
        }
    }

    @Test
    fun concurrentFirstAccessReturnsOneInstance() = runBlocking {
        // The library's test application has its own sandbox; this never opens the app's database.
        assertEquals("com.gaoshiqi.room.test", context.packageName)
        val instances = List(16) { async(Dispatchers.Default) { AppDatabase.getDatabase(context) } }.awaitAll()
        instances.forEach { assertSame(instances.first(), it) }
    }
}
