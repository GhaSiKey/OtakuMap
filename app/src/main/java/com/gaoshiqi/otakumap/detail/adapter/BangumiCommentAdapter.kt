package com.gaoshiqi.otakumap.detail.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.gaoshiqi.image.loadAvatar
import com.gaoshiqi.otakumap.R
import com.gaoshiqi.otakumap.data.bean.CommentData
import com.gaoshiqi.otakumap.data.bean.firstImageUrl
import com.gaoshiqi.otakumap.databinding.ItemCommentBinding
import com.gaoshiqi.otakumap.utils.BangumiUtils

/**
 * Created by gaoshiqi
 * on 2025/7/17 18:53
 * email: gaoshiqi@bilibili.com
 */
class BangumiCommentAdapter: ListAdapter<CommentData, BangumiCommentAdapter.CommentViewHolder>(
    CommentDiffCallback()) {
    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): CommentViewHolder {
        val binding = ItemCommentBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return CommentViewHolder(binding)
    }

    override fun onBindViewHolder(
        holder: CommentViewHolder,
        position: Int
    ) {
        holder.bind(getItem(position))
    }

    inner class CommentViewHolder(
        private val mBinding: ItemCommentBinding
    ): RecyclerView.ViewHolder(mBinding.root) {

        fun bind(item: CommentData) {
            val context = itemView.context
            val user = item.user
            mBinding.userName.text = user?.nickname.orEmpty().ifBlank {
                user?.username.orEmpty().ifBlank { context.getString(R.string.comment_anonymous) }
            }
            mBinding.subInfo.text = listOf(
                BangumiUtils.getCollectionStatus(item.type, context),
                BangumiUtils.formatTimeByInterval(item.updatedAt, context)
            ).filter { it.isNotBlank() }.joinToString(" · ")
            mBinding.comment.text = item.comment
            val avatar = user?.avatar?.let { firstImageUrl(it.large, it.medium, it.small) }
            mBinding.userAvatar.loadAvatar(avatar, R.drawable.placeholder_avatar)
        }
    }
}

class CommentDiffCallback: DiffUtil.ItemCallback<CommentData>() {
    override fun areItemsTheSame(
        oldItem: CommentData,
        newItem: CommentData
    ): Boolean {
        return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(
        oldItem: CommentData,
        newItem: CommentData
    ): Boolean {
        return oldItem == newItem
    }

}