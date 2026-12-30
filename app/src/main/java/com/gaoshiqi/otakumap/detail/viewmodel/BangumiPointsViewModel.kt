package com.gaoshiqi.otakumap.detail.viewmodel

import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gaoshiqi.otakumap.data.api.AnitabiClient
import com.gaoshiqi.otakumap.detail.adapter.PointListItem
import com.gaoshiqi.map.data.LitePoint
import com.gaoshiqi.otakumap.utils.normalizeAnitabiThumbnail
import com.gaoshiqi.otakumap.utils.toRequestError
import kotlinx.coroutines.launch

/**
 * Created by gaoshiqi
 * on 2025/6/22 21:07
 * email: gaoshiqi@bilibili.com
 */
class BangumiPointsViewModel(
    // 可注入以便单元测试；默认请求 Anitabi。ViewModelProvider 使用无参构造。
    private val fetchPoints: suspend (Int) -> List<LitePoint>
): ViewModel() {

    constructor() : this({ id -> AnitabiClient.instance.getSubjectPoints(id) })

    private val _state = MutableLiveData<BangumiPointsState>(null)
    val state = _state

    // 番剧信息由详情接口提供，点位由 Anitabi 提供。两个请求并行，返回顺序不确定。
    // 先保存原始点位，任一方到达时都重新组合并发布，确保最终点位带上番剧名和封面。
    private var subjectId: Int = 0
    private var subjectName: String = ""
    private var subjectCover: String = ""
    private var rawPoints: List<LitePoint>? = null
    private var loadingSubjectId: Int = 0

    /**
     * 设置番剧信息（详情接口成功后调用）。
     * 可以在 [loadPoints] 之前或之后调用；若点位已加载，会用新信息重新发布。
     */
    fun setSubjectInfo(id: Int, name: String, cover: String) {
        subjectId = id
        subjectName = name
        subjectCover = cover
        rawPoints?.let { publish(it) }
    }

    fun loadPoints(subjectId: Int) {
        // ViewPager 重建 Fragment 时会再次调用，已有数据或正在加载时不重复请求
        if (loadingSubjectId == subjectId && _state.value !is BangumiPointsState.ERROR) return
        loadingSubjectId = subjectId
        if (this.subjectId == 0) this.subjectId = subjectId
        _state.value = BangumiPointsState.LOADING
        viewModelScope.launch {
            try {
                val result = fetchPoints(subjectId)
                rawPoints = result
                publish(result)
            } catch (e: Exception) {
                loadingSubjectId = 0
                _state.value = BangumiPointsState.ERROR(e.toRequestError())
            }
        }
    }

    /** 绑定当前番剧信息并发布。生成新对象，避免修改已交给 UI 的实例。 */
    private fun publish(points: List<LitePoint>) {
        // Gson can omit fields even when the Parcelable declares them non-null.
        val bound = points.mapNotNull { point ->
            val id = point.id.orEmpty().takeIf { it.isNotBlank() } ?: return@mapNotNull null
            point.copy(
                id = id,
                name = point.name.orEmpty(),
                image = normalizeAnitabiThumbnail(point.image.orEmpty()),
                geo = point.geo.orEmpty(),
                subjectId = subjectId,
                subjectName = subjectName,
                subjectCover = subjectCover
            )
        }
        _state.value = BangumiPointsState.SUCCESS(handlePoints(bound))
    }

    private fun handlePoints(points: List<LitePoint>): List<PointListItem> {
        if (points.isEmpty()) return emptyList()

        // 按集数分组
        val groupedByEpisode = points.groupBy { normalizeEpisode(it.ep) }
        
        // 对集数进行排序
        val sortedEpisodes = groupedByEpisode.keys.sortedWith(compareBy {
            when {
                it.isEmpty() -> Int.MAX_VALUE  // "其他" 排在最后
                it.matches("\\d+".toRegex()) -> it.toIntOrNull() ?: Int.MAX_VALUE  // 数字按数值排序
                else -> 1000 + it.hashCode()  // 其他字符串排在数字后面
            }
        })

        val result = mutableListOf<PointListItem>()
        
        for (episode in sortedEpisodes) {
            // 添加集数标题
            result.add(PointListItem.Header(episode))
            
            // 添加该集数下的所有地点，按时间点排序
            val episodePoints = groupedByEpisode[episode]?.sortedBy { 
                it.s?.toIntOrNull() ?: Int.MAX_VALUE 
            } ?: emptyList()
            
            episodePoints.forEach { point ->
                result.add(PointListItem.Point(point))
            }
        }
        
        return result
    }
    
    // Keep a language-neutral key; headers and chips translate it at bind time.
    private fun normalizeEpisode(ep: String?): String = ep?.takeUnless { it.isBlank() || it == "null" }.orEmpty()

    // 为Fragment提供原始LitePoint列表的方法（用于地图功能）
    fun getRawPoints(): List<LitePoint> {
        return when (val currentState = _state.value) {
            is BangumiPointsState.SUCCESS -> {
                currentState.data.filterIsInstance<PointListItem.Point>()
                    .map { it.litePoint }
            }
            else -> emptyList()
        }
    }
    
    // 获取所有集数列表（用于Chip选择栏）
    fun getEpisodeList(): List<String> {
        return when (val currentState = _state.value) {
            is BangumiPointsState.SUCCESS -> {
                currentState.data.filterIsInstance<PointListItem.Header>()
                    .map { it.episode }
            }
            else -> emptyList()
        }
    }
    
    // 根据集数查找在列表中的位置
    fun getPositionForEpisode(episode: String): Int {
        return when (val currentState = _state.value) {
            is BangumiPointsState.SUCCESS -> {
                currentState.data.indexOfFirst { 
                    it is PointListItem.Header && it.episode == episode 
                }
            }
            else -> -1
        }
    }
}