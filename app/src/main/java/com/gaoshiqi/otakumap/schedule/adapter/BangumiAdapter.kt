package com.gaoshiqi.otakumap.schedule.adapter

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.recyclerview.widget.RecyclerView
import com.gaoshiqi.image.loadCover
import com.gaoshiqi.otakumap.R
import com.gaoshiqi.otakumap.data.bean.SubjectSmall
import com.gaoshiqi.otakumap.detail.BangumiDetailActivity
import com.gaoshiqi.otakumap.utils.BangumiUtils
import com.gaoshiqi.otakumap.utils.bindSubjectTitles

/**
 * Created by gaoshiqi
 * on 2025/5/30 14:05
 * email: gaoshiqi@bilibili.com
 */
class BangumiAdapter: RecyclerView.Adapter<BangumiViewHolder>() {
    private var mData: List<SubjectSmall>? = null

    @SuppressLint("NotifyDataSetChanged")
    fun setData(data: List<SubjectSmall>) {
        mData = data
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BangumiViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_bangumi_card, parent, false)
        return BangumiViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: BangumiViewHolder,
        position: Int
    ) {
        mData?.get(position)?.apply {
            holder.setView(this)
        } ?: return
    }

    override fun getItemCount(): Int {
        return mData?.size ?: 0
    }

    override fun getItemId(position: Int): Long {
        return position.toLong()
    }
}

class BangumiViewHolder(val view: View): RecyclerView.ViewHolder(view) {
    val container: ConstraintLayout = view.findViewById(R.id.bangumi_card_container)
    val image: ImageView = view.findViewById(R.id.iv_cover)
    val title: TextView = view.findViewById(R.id.tv_title)
    val titleCn: TextView = view.findViewById(R.id.tv_title_cn)
    val sidContainer: LinearLayout = view.findViewById(R.id.sid_container)
    val sid: TextView = view.findViewById(R.id.tv_sid)
    val airDate: TextView = view.findViewById(R.id.tv_air_date)
    val onDoing: TextView = view.findViewById(R.id.tv_on_doing)
    val score: TextView = view.findViewById(R.id.tv_score)
    val scoreCount: TextView = view.findViewById(R.id.tv_score_count)

    fun setView(data: SubjectSmall) {
        val context = view.context
        image.loadCover(data.images?.coverUrl, R.drawable.placeholder_cover)
        bindSubjectTitles(title, titleCn, data.name, data.nameCn)
        sidContainer.visibility = if (data.id == null) View.GONE else View.VISIBLE
        sid.text = data.id?.let { context.getString(R.string.item_id_format, it.toString()) }
        airDate.text = data.airDate?.takeIf { it.isNotBlank() }?.let {
            context.getString(R.string.card_air_date_format, it)
        } ?: context.getString(R.string.detail_air_date_unknown)
        onDoing.text = context.getString(
            R.string.card_watching_count_format, BangumiUtils.convertCount(data.collection?.doing ?: 0, context)
        )
        score.text = BangumiUtils.formatScore(data.rating?.score, context)
        scoreCount.text = context.getString(
            R.string.card_score_count_format, BangumiUtils.convertCount(data.rating?.total ?: 0, context)
        )

        sidContainer.setOnClickListener {
            val id = data.id ?: return@setOnClickListener
            BangumiUtils.copyContentToClipboard(id.toString(), context)
            Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
        }

        container.setOnClickListener {
            data.id?.let {
                BangumiDetailActivity.start(view.context, it)
            }
        }
    }


}