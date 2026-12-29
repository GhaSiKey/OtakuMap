package com.gaoshiqi.map.widget

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import com.gaoshiqi.image.loadSceneThumbnail
import com.gaoshiqi.map.PointBookmarks
import com.gaoshiqi.map.R
import com.gaoshiqi.map.bookmarkId
import com.gaoshiqi.map.data.LitePoint
import com.gaoshiqi.map.databinding.ItemLitePointBinding
import com.gaoshiqi.map.utils.GoogleMapUtils
import java.util.Locale

class LitePointAdapter(
    private val points: List<LitePoint>
) : RecyclerView.Adapter<LitePointAdapter.LitePointViewHolder>() {

    internal var onBookmarkClick: ((LitePoint, Boolean) -> Unit)? = null
    internal var onPointClick: ((Int) -> Unit)? = null

    private val episodeTimestamp = Regex("""[0-9]+:[0-5][0-9]""")
    private val statePayload = Any()
    internal var selectedPosition = RecyclerView.NO_POSITION
        set(value) {
            if (field == value) return
            val previous = field
            field = value
            if (previous in points.indices) notifyItemChanged(previous, statePayload)
            if (value in points.indices) notifyItemChanged(value, statePayload)
        }

    private var bookmarks = PointBookmarks()
    // A location may appear more than once. Every occurrence shares one database identity.
    private val positionsById = points.indices.groupBy { points[it].bookmarkId }.filterKeys { it != null }

    // 集数到颜色的映射（由外部设置）
    private var episodeColorMap: Map<String, Int> = emptyMap()

    inner class LitePointViewHolder(
        private val binding: ItemLitePointBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(litePoint: LitePoint, position: Int) {
            binding.itemCover.loadSceneThumbnail(
                litePoint.image, R.drawable.placeholder_landscape, binding.itemCoverStatus
            )
            val unnamed = binding.root.context.getString(R.string.unnamed_point)
            binding.itemTitle.text = litePoint.displayName(unnamed)

            // 设置集数角标
            setupEpisodeBadge(litePoint)

            // 副标题只显示番剧名和时间
            val subtitle = buildSubtitle(litePoint)
            binding.itemSubtitle.text = subtitle

            bindState(position)
            onPointClick?.let { select ->
                binding.root.setOnClickListener { select(position) }
            }

            binding.btnOpenMaps.setOnClickListener {
                if (litePoint.geo.size >= 2) {
                    GoogleMapUtils.openInGoogleMaps(
                        itemView.context,
                        litePoint.geo[0],
                        litePoint.geo[1],
                        litePoint.displayName()
                    )
                }
            }
        }

        fun bindState(position: Int) {
            binding.root.isSelected = position == selectedPosition
            binding.btnBookmark.bindBookmark(points[position], bookmarks) { point, saved ->
                val id = point.bookmarkId ?: return@bindBookmark
                if (bookmarks.canChange(id) && bookmarks.isSaved(id) != saved) {
                    onBookmarkClick?.invoke(point, saved)
                }
            }
        }

        private fun setupEpisodeBadge(point: LitePoint) {
            val ep = point.ep
            if (!ep.isNullOrBlank() && ep != "null") {
                binding.itemEpisodeBadge.visibility = android.view.View.VISIBLE
                binding.itemEpisodeBadge.text = formatEpisode(ep)

                // 设置角标背景颜色，与地图标记颜色一致
                val normalizedEp = normalizeEpisode(ep)
                val colorIndex = episodeColorMap[normalizedEp] ?: 0
                val hue = getMarkerHue(colorIndex)
                val color = hsvToRgb(hue)

                // 不透明底色避免浅色标记（如黄、青）上的白字被背景图片淹没。
                binding.itemEpisodeBadge.setTextColor(
                    if (ColorUtils.calculateContrast(Color.WHITE, color) >= 4.5) Color.WHITE else Color.BLACK
                )
                val drawable = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 12f * binding.root.context.resources.displayMetrics.density
                    setColor(color)
                }
                binding.itemEpisodeBadge.background = drawable
            } else {
                binding.itemEpisodeBadge.visibility = android.view.View.GONE
            }
        }

        private fun formatEpisode(ep: String): String {
            return when {
                ep.matches("\\d+".toRegex()) -> "EP$ep"
                else -> ep
            }
        }

        private fun normalizeEpisode(ep: String?): String {
            return when {
                ep.isNullOrBlank() || ep == "null" -> "其他"
                ep.matches("\\d+".toRegex()) -> ep
                else -> ep
            }
        }

        private fun getMarkerHue(index: Int): Float {
            val hues = floatArrayOf(
                0f,    // RED
                210f,  // AZURE
                120f,  // GREEN
                30f,   // ORANGE
                270f,  // VIOLET
                180f,  // CYAN
                300f,  // MAGENTA
                60f,   // YELLOW
                330f,  // ROSE
                240f,  // BLUE
            )
            return hues[index % hues.size]
        }

        private fun hsvToRgb(hue: Float): Int {
            val hsv = floatArrayOf(hue, 0.8f, 0.9f)
            return Color.HSVToColor(hsv)
        }

        private fun buildSubtitle(point: LitePoint): String {
            val parts = mutableListOf<String>()
            if (point.subjectName.isNotEmpty()) {
                parts.add(point.subjectName)
            }
            // 只显示时间，不显示集数（集数已在角标中）
            val timeStr = point.s?.toIntOrNull()?.takeIf { it >= 0 }?.let { seconds ->
                String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
            } ?: point.s?.takeIf { episodeTimestamp.matches(it) }
            if (!timeStr.isNullOrEmpty()) {
                parts.add(timeStr)
            }
            return parts.joinToString(" · ")
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LitePointViewHolder {
        val binding = ItemLitePointBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return LitePointViewHolder(binding)
    }

    override fun onBindViewHolder(holder: LitePointViewHolder, position: Int) {
        holder.bind(points[position], position)
    }

    override fun onBindViewHolder(holder: LitePointViewHolder, position: Int, payloads: MutableList<Any>) {
        // 更新选中/收藏状态时保留封面和重试状态，不重新发起图片请求。
        if (statePayload in payloads) holder.bindState(position) else onBindViewHolder(holder, position)
    }

    override fun getItemCount() = points.size

    internal fun setBookmarks(next: PointBookmarks) {
        val previous = bookmarks
        bookmarks = next
        if ((previous.savedIds == null) != (next.savedIds == null)) {
            // All valid buttons change availability together on the first read or a new subscription.
            notifyItemRangeChanged(0, itemCount, statePayload)
            return
        }
        for ((id, positions) in positionsById) {
            if (id == null) continue
            if (previous.isSaved(id) != next.isSaved(id) || previous.canChange(id) != next.canChange(id)) {
                positions.forEach { notifyItemChanged(it, statePayload) }
            }
        }
    }

    fun setEpisodeColorMap(colorMap: Map<String, Int>) {
        episodeColorMap = colorMap
        notifyDataSetChanged()
    }
}
