package com.gaoshiqi.map

import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.annotation.MainThread
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gaoshiqi.map.data.LitePoint
import com.gaoshiqi.room.PointBookmarkStore
import com.gaoshiqi.room.SavedPointEntity
import com.gaoshiqi.room.SavedPointRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

internal val LitePoint.bookmarkId: String?
    get() = if (subjectId > 0 && id.isNotBlank()) SavedPointEntity.generateId(subjectId, id) else null

private fun LitePoint.toBookmark(key: String) = SavedPointEntity(
    id = key, subjectId = subjectId, subjectName = subjectName, subjectCover = subjectCover,
    pointId = id, pointName = name, pointNameCn = cn.orEmpty(), pointImage = image,
    lat = lat(), lng = lng(), episode = ep, timeInEpisode = s
)

internal data class PointBookmarks(
    val savedIds: Set<String>? = null,
    val pending: Set<String> = emptySet()
) {
    fun canChange(key: String): Boolean = savedIds != null && key !in pending
    fun isSaved(key: String): Boolean = savedIds?.contains(key) == true
}

/** Activity scope lets a save finish across rotation and dismissal of a bottom sheet. */
internal class PointBookmarkViewModel(
    private val store: PointBookmarkStore,
    private val notify: (Int) -> Unit
) : ViewModel() {
    private val pending = MutableStateFlow<Set<String>>(emptySet())

    // Only Room supplies saved state. Re-entering STARTED first disables stale actions until a fresh read.
    fun observe(subjectIds: List<Int>): Flow<PointBookmarks> =
        store.observeSavedIds(subjectIds).combine(pending) { saved, busy -> PointBookmarks(saved, busy) }
            .onStart { emit(PointBookmarks()) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(PointBookmarks())
                notify(R.string.point_read_failed)
            }

    @MainThread
    fun setSaved(point: LitePoint, saved: Boolean) {
        val key = point.bookmarkId ?: return
        if (key in pending.value || (saved && !point.hasValidGeo())) return
        pending.value += key
        viewModelScope.launch {
            try {
                if (store.setSaved(point.toBookmark(key), saved)) {
                    notify(if (saved) R.string.point_saved else R.string.point_unsaved)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notify(R.string.point_save_failed)
            } finally {
                pending.value -= key
            }
        }
    }

    companion object {
        fun from(activity: ComponentActivity): PointBookmarkViewModel {
            val app = activity.application
            val factory = viewModelFactory {
                initializer {
                    PointBookmarkViewModel(SavedPointRepository(app)) { message ->
                        Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            return ViewModelProvider(activity, factory)[PointBookmarkViewModel::class.java]
        }
    }
}
