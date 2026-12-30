package com.gaoshiqi.room

import android.content.Context
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** Each test starts with an independently exported release schema, never the user's database. */
@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val name = "migration-${UUID.randomUUID()}.db"

    @get:Rule
    val helper = MigrationTestHelper(instrumentation, AppDatabase::class.java)

    @After
    fun cleanup() {
        context.deleteDatabase(name)
    }

    @Test fun fromVersionOne() = verifyUpgrade(1)
    @Test fun fromVersionTwo() = verifyUpgrade(2)
    @Test fun fromVersionThree() = verifyUpgrade(3)
    @Test fun fromVersionFour() = verifyUpgrade(4)
    @Test fun existingVersionFive() = verifyUpgrade(5)

    private inline fun <T> withDatabase(block: (AppDatabase) -> T): T {
        val db = AppDatabase.create(context, name)
        return try {
            block(db)
        } finally {
            db.close()
        }
    }

    private fun verifyUpgrade(version: Int) = runBlocking {
        val anime = AnimeEntity(
            42, "タイトル", "中文名", "http://lain.bgm.tv/cover.jpg", 1700000000001L,
            if (version >= 4) CollectionStatus.ON_HOLD else CollectionStatus.DOING,
            if (version >= 4) 7 else 0, if (version >= 4) 12 else 0
        )
        val point = SavedPointEntity(
            "42_tokyo", 42, "作品", "cover", "tokyo", "駅", "车站", "scene.webp&plan=h160",
            35.125, 139.5, null, "6:38", 1700000000002L
        )
        val history = SearchHistoryEntity("旅途 ' ロケ地", 1700000000003L)
        val recent = RecentViewEntity(42, "Anime", "旧记录", "cover", 8.25, 1700000000004L)
        helper.createDatabase(name, version).use { db ->
            val values = listOf(anime.id, anime.name, anime.nameCn, anime.imageUrl, anime.bookmarkTime)
            if (version < 4) {
                db.execSQL("INSERT INTO bookmarked_anime VALUES (?,?,?,?,?)", values.toTypedArray())
            } else {
                val progress = listOf(anime.collectionStatus, anime.watchedEpisodes, anime.totalEpisodes)
                db.execSQL("INSERT INTO bookmarked_anime VALUES (?,?,?,?,?,?,?,?)", (values + progress).toTypedArray())
            }
            if (version >= 2) {
                db.execSQL("INSERT INTO saved_points VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)", arrayOf(
                    point.id, point.subjectId, point.subjectName, point.subjectCover, point.pointId, point.pointName,
                    point.pointNameCn, point.pointImage, point.lat, point.lng, point.episode, point.timeInEpisode, point.savedTime
                ))
            }
            if (version >= 3) {
                db.execSQL("INSERT INTO search_history VALUES (?,?)", arrayOf(history.keyword, history.searchTime))
            }
            if (version >= 5) {
                db.execSQL("INSERT INTO recent_views VALUES (?,?,?,?,?,?)", arrayOf(
                    recent.id, recent.name, recent.nameCn, recent.imageUrl, recent.score, recent.viewTime
                ))
            }
        }
        withDatabase { db ->
            assertEquals(5, db.openHelper.writableDatabase.version)
            assertEquals(listOf(anime), db.animeDao().getAll().first())
            assertEquals(if (version >= 2) listOf(point) else emptyList(), db.savedPointDao().getAll().first())
            assertEquals(if (version >= 3) listOf(history) else emptyList(), db.searchHistoryDao().getRecentHistory().first())
            assertEquals(if (version >= 5) listOf(recent) else emptyList(), db.recentViewDao().getRecent().first())
            db.animeDao().updateProgress(42, 9)
            if (version < 2) db.savedPointDao().insert(point)
            if (version < 3) db.searchHistoryDao().insert(history)
            if (version < 5) db.recentViewDao().insert(recent)
        }
        // Verify persistence on a second open, including new writes to tables added by the migration.
        withDatabase { db ->
            assertEquals(anime.copy(watchedEpisodes = 9), db.animeDao().getById(42))
            assertEquals(listOf(point), db.savedPointDao().getAll().first())
            assertEquals(listOf(history), db.searchHistoryDao().getRecentHistory().first())
            assertEquals(listOf(recent), db.recentViewDao().getRecent().first())
        }
    }

    @Test
    fun everyStepMatchesTheReleasedSchema() {
        helper.createDatabase(name, 1).close()
        for (target in 2..5) {
            helper.runMigrationsAndValidate(name, target, true, *AppDatabase.migrations.toTypedArray()).close()
        }
    }

    @Test
    fun missingPathDoesNotRecreateOrEmptyTheDatabase() {
        helper.createDatabase(name, 5).use { db ->
            db.execSQL("INSERT INTO search_history VALUES ('preserve', 88)")
            db.version = 6 // simulate a newer database with no downgrade path
        }
        val error = runCatching {
            withDatabase { it.openHelper.writableDatabase.version }
        }.exceptionOrNull()
        assertTrue("Expected a missing downgrade error, got $error", error is IllegalStateException)
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            assertEquals(6, db.version)
            db.rawQuery("SELECT keyword FROM search_history", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("preserve", it.getString(0))
            }
        }
    }
}
