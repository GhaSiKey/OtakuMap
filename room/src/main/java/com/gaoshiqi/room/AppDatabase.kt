package com.gaoshiqi.room

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [AnimeEntity::class, SavedPointEntity::class, SearchHistoryEntity::class, RecentViewEntity::class],
    version = 5,
    exportSchema = true
)
abstract class AppDatabase: RoomDatabase() {
    abstract fun animeDao(): AnimeDao
    abstract fun savedPointDao(): SavedPointDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun recentViewDao(): RecentViewDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS saved_points (
                        id TEXT NOT NULL PRIMARY KEY,
                        subjectId INTEGER NOT NULL,
                        subjectName TEXT NOT NULL,
                        subjectCover TEXT NOT NULL,
                        pointId TEXT NOT NULL,
                        pointName TEXT NOT NULL,
                        pointNameCn TEXT NOT NULL,
                        pointImage TEXT NOT NULL,
                        lat REAL NOT NULL,
                        lng REAL NOT NULL,
                        episode TEXT,
                        timeInEpisode TEXT,
                        savedTime INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS search_history (
                        keyword TEXT NOT NULL PRIMARY KEY,
                        searchTime INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Migration from version 3 to 4:
         * - Add collectionStatus column (default = 3, meaning "在看")
         * - Add watchedEpisodes column (default = 0)
         * - Add totalEpisodes column (default = 0)
         */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bookmarked_anime ADD COLUMN collectionStatus INTEGER NOT NULL DEFAULT 3")
                db.execSQL("ALTER TABLE bookmarked_anime ADD COLUMN watchedEpisodes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE bookmarked_anime ADD COLUMN totalEpisodes INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Migration from version 4 to 5:
         * - Create recent_views table for browsing history
         */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS recent_views (
                        id INTEGER NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        nameCn TEXT NOT NULL,
                        imageUrl TEXT NOT NULL,
                        score REAL NOT NULL,
                        viewTime INTEGER NOT NULL
                    )
                """.trimIndent())
            }
        }

        internal val migrations: List<Migration> = listOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)

        // Tests use the production builder with a separate file. A missing migration must never erase bookmarks.
        internal fun create(context: Context, name: String): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, name)
                .addMigrations(*migrations.toTypedArray())
                .build()

        fun getDatabase(context: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: create(context, "anime_database").also { INSTANCE = it }
        }
    }
}
