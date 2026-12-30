package com.gaoshiqi.otakumap.savedpoints

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.gaoshiqi.image.loadSceneThumbnail
import com.gaoshiqi.otakumap.R
import com.gaoshiqi.otakumap.databinding.ItemSavedPointBinding
import com.gaoshiqi.room.SavedPointEntity
import com.gaoshiqi.otakumap.utils.BangumiUtils

/**
 * 横向地点列表适配器
 */
class SavedPointAdapter(
    private val onPointClick: (SavedPointEntity) -> Unit
) : ListAdapter<SavedPointEntity, SavedPointAdapter.ViewHolder>(DiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemSavedPointBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemSavedPointBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(point: SavedPointEntity) {
            // 地点图片
            binding.ivPointImage.loadSceneThumbnail(
                point.pointImage, R.drawable.placeholder_landscape, binding.pointImageStatus
            )

            // 地点名称（优先中文名）
            binding.tvPointName.text = point.pointNameCn.ifBlank { point.pointName }.ifBlank {
                binding.root.context.getString(com.gaoshiqi.map.R.string.unnamed_point)
            }

            // 出现时间
            binding.tvEpisodeTime.text = BangumiUtils.episodeTime(
                point.episode, point.timeInEpisode, binding.root.context
            )

            // 点击事件
            binding.root.setOnClickListener {
                onPointClick(point)
            }
        }
    }

    class DiffCallback : DiffUtil.ItemCallback<SavedPointEntity>() {
        override fun areItemsTheSame(oldItem: SavedPointEntity, newItem: SavedPointEntity): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: SavedPointEntity, newItem: SavedPointEntity): Boolean {
            return oldItem == newItem
        }
    }
}
