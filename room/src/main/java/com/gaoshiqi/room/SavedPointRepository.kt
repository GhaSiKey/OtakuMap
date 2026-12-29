package com.gaoshiqi.room

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

interface PointBookmarkStore {
    fun observeSavedIds(subjectIds: List<Int>): Flow<Set<String>>
    suspend fun setSaved(point: SavedPointEntity, saved: Boolean): Boolean
}

class SavedPointRepository internal constructor(private val savedPointDao: SavedPointDao) : PointBookmarkStore {
    constructor(context: Context) : this(AppDatabase.getDatabase(context).savedPointDao())

    override fun observeSavedIds(subjectIds: List<Int>): Flow<Set<String>> {
        val ids = subjectIds.filter { it > 0 }.distinct()
        if (ids.isEmpty()) return flowOf(emptySet())
        return savedPointDao.observeIds(ids).map { it.toSet() }.distinctUntilChanged()
    }

    /** Apply the action the user saw, rather than inverting a possibly stale database value. */
    override suspend fun setSaved(point: SavedPointEntity, saved: Boolean): Boolean = if (saved) {
        savedPointDao.insertIfAbsent(point) != -1L
    } else {
        savedPointDao.deleteById(point.id) != 0
    }

    val allSavedPoints: Flow<List<SavedPointEntity>> = savedPointDao.getAll()

    fun getSavedPointsBySubject(subjectId: Int): Flow<List<SavedPointEntity>> {
        return savedPointDao.getBySubjectId(subjectId)
    }

    suspend fun savePoint(point: SavedPointEntity) {
        savedPointDao.insert(point)
    }

    suspend fun removePoint(point: SavedPointEntity) {
        savedPointDao.delete(point)
    }

    suspend fun removePointById(id: String) {
        savedPointDao.deleteById(id)
    }

    suspend fun isSaved(subjectId: Int, pointId: String): Boolean {
        return savedPointDao.isSaved(subjectId, pointId)
    }

    suspend fun isSaved(id: String): Boolean {
        return savedPointDao.isSaved(id)
    }
}
