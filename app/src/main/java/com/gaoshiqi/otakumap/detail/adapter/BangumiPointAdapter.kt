package com.gaoshiqi.otakumap.detail.adapter

import android.app.Activity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.gaoshiqi.image.loadSceneThumbnail
import com.gaoshiqi.image.viewer.ImageViewerActivity
import com.gaoshiqi.otakumap.R
import com.gaoshiqi.otakumap.utils.BangumiUtils
import com.gaoshiqi.map.data.LitePoint

/**
 * Created by gaoshiqi
 * on 2025/6/22 21:46
 * email: gaoshiqi@bilibili.com
 */
class BangumiPointAdapter(
    private val OnItemClickListener: (LitePoint) -> Unit
): RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    
    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_POINT = 1
    }
    
    private var items: List<PointListItem> = emptyList()

    fun updateList(list: List<PointListItem>) {
        items = list
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int {
        return when (items[position]) {
            is PointListItem.Header -> TYPE_HEADER
            is PointListItem.Point -> TYPE_POINT
        }
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): RecyclerView.ViewHolder {
        return when (viewType) {
            TYPE_HEADER -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_episode_header, parent, false)
                HeaderViewHolder(view)
            }
            TYPE_POINT -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_point, parent, false)
                PointViewHolder(view)
            }
            else -> throw IllegalArgumentException("Unknown view type: $viewType")
        }
    }

    override fun onBindViewHolder(
        holder: RecyclerView.ViewHolder,
        position: Int
    ) {
        when (val item = items[position]) {
            is PointListItem.Header -> {
                (holder as HeaderViewHolder).bind(item.episode)
            }
            is PointListItem.Point -> {
                (holder as PointViewHolder).bind(item.litePoint)
                holder.itemView.setOnClickListener {
                    OnItemClickListener(item.litePoint)
                }
            }
        }
    }

    override fun getItemCount(): Int {
        return items.size
    }

    inner class HeaderViewHolder(itemView: View): RecyclerView.ViewHolder(itemView) {
        private val tvEpisodeTitle: TextView = itemView.findViewById(R.id.tvEpisodeTitle)

        fun bind(episode: String) {
            tvEpisodeTitle.text = BangumiUtils.episodeLabel(episode, itemView.context)
        }
    }

    inner class PointViewHolder(itemView: View): RecyclerView.ViewHolder(itemView) {
        private val pointImage: ImageView = itemView.findViewById(R.id.pointImage)
        private val imageStatus: TextView = itemView.findViewById(R.id.pointImageStatus)
        private val pointName: TextView = itemView.findViewById(R.id.pointName)
        private val pointId: TextView = itemView.findViewById(R.id.pointId)
        private val pointEp: TextView = itemView.findViewById(R.id.pointEpisode)

        fun bind(point: LitePoint) {
            val context = itemView.context
            val imageUrl = point.image.takeIf { it.isNotBlank() }
            val title = point.displayName(context.getString(com.gaoshiqi.map.R.string.unnamed_point))
            pointImage.loadSceneThumbnail(imageUrl, R.drawable.placeholder_landscape, imageStatus)
            pointName.text = title
            pointId.text = context.getString(R.string.item_id_format, point.id)
            pointEp.text = BangumiUtils.episodeTime(point.ep, point.s, context)
            pointImage.contentDescription = imageUrl?.let { title }
            pointImage.setOnClickListener(if (imageUrl == null) null else View.OnClickListener {
                val activity = context as? Activity ?: return@OnClickListener
                ImageViewerActivity.startWithSharedElement(activity, imageUrl, pointImage)
            })
            pointImage.isClickable = imageUrl != null
        }
    }
}
