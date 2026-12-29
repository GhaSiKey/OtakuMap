package com.gaoshiqi.map

import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.gaoshiqi.map.data.LitePoint
import com.gaoshiqi.map.databinding.ActivityMapsBinding
import com.gaoshiqi.map.widget.CustomInfoView
import com.gaoshiqi.map.widget.LitePointAdapter
import com.gaoshiqi.map.widget.PointSidePanel
import com.gaoshiqi.room.SavedPointEntity
import com.gaoshiqi.room.SavedPointRepository
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapColorScheme
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import kotlinx.coroutines.launch
import kotlin.math.abs

class MapActivity : AppCompatActivity(), OnMapReadyCallback {

    companion object {
        private const val EXTRA_POINTS = "extra_points"
        private const val STATE_CURRENT_POSITION = "state_current_position"

        /**
         * 打开全屏地图。点位通过 Intent 传递，系统会在配置变化和进程恢复时自动保留。
         * 单番剧点位通常在百条以内（约 20 KB），远低于 Binder 事务上限。
         */
        fun start(context: Context, points: List<LitePoint>) {
            val intent = Intent(context, MapActivity::class.java).apply {
                putParcelableArrayListExtra(EXTRA_POINTS, ArrayList(points))
            }
            context.startActivity(intent)
        }
    }

    private var mMap: GoogleMap? = null
    private lateinit var mBinding: ActivityMapsBinding
    private var mPoints: List<LitePoint> = emptyList()

    // 卡片和 Marker 都使用 mPoints 的原始下标，坐标无效的点位没有 Marker。
    private val mMarkersByPosition = mutableMapOf<Int, Marker>()
    private var mAdapter: LitePointAdapter? = null
    private var mCurrentPosition = 0
    private var sidePanel: PointSidePanel? = null

    private val repository: SavedPointRepository by lazy {
        SavedPointRepository(this)
    }
    private val savedStates = mutableMapOf<Int, Boolean>()

    // 集数到颜色索引的映射
    private val episodeColorMap = mutableMapOf<String, Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        mBinding = ActivityMapsBinding.inflate(layoutInflater)
        setContentView(mBinding.root)
        ViewCompat.setOnApplyWindowInsetsListener(mBinding.root) { view, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }

        mPoints = readPoints()
        if (mPoints.isEmpty()) {
            finish()
            return
        }
        mCurrentPosition = (savedInstanceState?.getInt(STATE_CURRENT_POSITION) ?: 0)
            .coerceIn(0, mPoints.lastIndex)

        mBinding.btnBack.setOnClickListener { finish() }
        initEpisodeColorMap()
        setupPointCards()
        loadBookmarkStates()

        val mapFragment = supportFragmentManager.findFragmentById(R.id.map) as SupportMapFragment
        mapFragment.getMapAsync(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_CURRENT_POSITION, mCurrentPosition)
    }

    private fun readPoints(): List<LitePoint> {
        val points = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(EXTRA_POINTS, LitePoint::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra(EXTRA_POINTS)
        }
        return points.orEmpty()
    }

    private fun setupPointCards() {
        val adapter = LitePointAdapter(mPoints)
        mAdapter = adapter
        adapter.onBookmarkClick = ::toggleBookmark
        adapter.setEpisodeColorMap(episodeColorMap)

        mBinding.pointList?.let { list ->
            sidePanel = PointSidePanel(list, adapter, mCurrentPosition, ::selectPoint)
            return
        }

        val pager = requireNotNull(mBinding.viewPager)
        pager.adapter = adapter
        pager.offscreenPageLimit = 1
        pager.setCurrentItem(mCurrentPosition, false)
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) = selectPoint(position)
        })
        pager.addItemDecoration(object : RecyclerView.ItemDecoration() {
            override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
                val gap = (10 * resources.displayMetrics.density).toInt()
                outRect.left = gap
                outRect.right = gap
            }
        })
        pager.setPageTransformer { page, position ->
            val scale = 1 - abs(position) * 0.15f
            page.scaleX = scale
            page.scaleY = scale
            page.translationX = -page.width * 0.15f * position
        }
    }

    private fun selectPoint(position: Int) {
        mCurrentPosition = position
        highlightMarker(position)
    }

    override fun onMapReady(googleMap: GoogleMap) {
        mMap = googleMap
        googleMap.mapType = GoogleMap.MAP_TYPE_NORMAL
        googleMap.setMapColorScheme(MapColorScheme.FOLLOW_SYSTEM)

        setupInfoWindowAdapter(googleMap)

        val unnamed = getString(R.string.unnamed_point)
        mMarkersByPosition.clear()
        mPoints.forEachIndexed { index, point ->
            if (!point.hasValidGeo()) return@forEachIndexed
            val marker = googleMap.addMarker(
                MarkerOptions()
                    .position(LatLng(point.lat(), point.lng()))
                    .title(point.displayName(unnamed))
                    .snippet(point.subjectName)
                    .icon(BitmapDescriptorFactory.defaultMarker(getMarkerHueByEpisode(point.ep)))
                    .alpha(0.6f)
            )
            marker?.let {
                it.tag = index
                mMarkersByPosition[index] = it
            }
        }

        highlightMarker(mCurrentPosition)

        googleMap.setOnMarkerClickListener { marker ->
            (marker.tag as? Int)?.let { position ->
                sidePanel?.select(position) ?: mBinding.viewPager?.setCurrentItem(position, true)
            }
            true
        }
    }

    private fun setupInfoWindowAdapter(googleMap: GoogleMap) {
        val customInfoView = CustomInfoView(this)
        googleMap.setInfoWindowAdapter(object : GoogleMap.InfoWindowAdapter {
            override fun getInfoWindow(marker: Marker): View? = null
            override fun getInfoContents(marker: Marker): View {
                val imageUrl = (marker.tag as? Int)?.let { mPoints.getOrNull(it)?.image }
                customInfoView.setMarker(marker, imageUrl)
                return customInfoView
            }
        })
    }

    /**
     * 高亮当前卡片对应的 Marker。
     * [position] 是 mPoints 下标；该点位坐标无效时没有 Marker，只取消其他高亮。
     */
    private fun highlightMarker(position: Int) {
        mMarkersByPosition.values.forEach {
            it.alpha = 0.6f
            it.hideInfoWindow()
        }
        val marker = mMarkersByPosition[position] ?: return
        marker.alpha = 1.0f
        mMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(marker.position, 15f))
        marker.showInfoWindow()
    }

    private fun getMarkerHue(index: Int): Float {
        val hues = floatArrayOf(
            BitmapDescriptorFactory.HUE_RED,
            BitmapDescriptorFactory.HUE_AZURE,
            BitmapDescriptorFactory.HUE_GREEN,
            BitmapDescriptorFactory.HUE_ORANGE,
            BitmapDescriptorFactory.HUE_VIOLET,
            BitmapDescriptorFactory.HUE_CYAN,
            BitmapDescriptorFactory.HUE_MAGENTA,
            BitmapDescriptorFactory.HUE_YELLOW,
            BitmapDescriptorFactory.HUE_ROSE,
            BitmapDescriptorFactory.HUE_BLUE,
        )
        return hues[index % hues.size]
    }

    /**
     * 初始化集数到颜色索引的映射
     * 收集所有不同的集数，按顺序分配颜色索引
     */
    private fun initEpisodeColorMap() {
        // 收集所有不同的集数，使用 normalizeEpisode 统一格式
        val episodes = mPoints.map { normalizeEpisode(it.ep) }.distinct()

        // 按集数排序：数字集数按数值排序，"其他"排最后
        val sortedEpisodes = episodes.sortedWith(compareBy {
            when {
                it == "其他" -> Int.MAX_VALUE
                it.matches("\\d+".toRegex()) -> it.toIntOrNull() ?: Int.MAX_VALUE
                else -> 1000 + it.hashCode()
            }
        })

        // 为每个集数分配颜色索引
        sortedEpisodes.forEachIndexed { index, episode ->
            episodeColorMap[episode] = index
        }
    }

    /**
     * 根据集数获取标记颜色
     */
    private fun getMarkerHueByEpisode(ep: String?): Float {
        val normalizedEp = normalizeEpisode(ep)
        val colorIndex = episodeColorMap[normalizedEp] ?: 0
        return getMarkerHue(colorIndex)
    }

    /**
     * 统一集数格式
     */
    private fun normalizeEpisode(ep: String?): String {
        return when {
            ep.isNullOrBlank() || ep == "null" -> "其他"
            ep.matches("\\d+".toRegex()) -> ep
            else -> ep
        }
    }

    private fun loadBookmarkStates() {
        lifecycleScope.launch {
            mPoints.forEachIndexed { index, point ->
                if (point.subjectId != 0) {
                    savedStates[index] = repository.isSaved(point.subjectId, point.id)
                }
            }
            mAdapter?.setBookmarkStates(savedStates)
        }
    }

    private fun toggleBookmark(point: LitePoint, position: Int) {
        if (point.subjectId == 0) return

        lifecycleScope.launch {
            try {
                val isSaved = savedStates[position] == true
                if (isSaved) {
                    val id = SavedPointEntity.generateId(point.subjectId, point.id)
                    repository.removePointById(id)
                    savedStates[position] = false
                    Toast.makeText(this@MapActivity, R.string.point_unsaved, Toast.LENGTH_SHORT).show()
                } else {
                    val entity = SavedPointEntity(
                        id = SavedPointEntity.generateId(point.subjectId, point.id),
                        subjectId = point.subjectId,
                        subjectName = point.subjectName,
                        subjectCover = point.subjectCover,
                        pointId = point.id,
                        pointName = point.name,
                        pointNameCn = point.cn ?: "",
                        pointImage = point.image,
                        lat = point.lat(),
                        lng = point.lng(),
                        episode = point.ep,
                        timeInEpisode = point.s
                    )
                    repository.savePoint(entity)
                    savedStates[position] = true
                    Toast.makeText(this@MapActivity, R.string.point_saved, Toast.LENGTH_SHORT).show()
                }
                mAdapter?.updateBookmarkState(position, savedStates[position] == true)
            } catch (e: Exception) {
                Toast.makeText(this@MapActivity, R.string.point_save_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
