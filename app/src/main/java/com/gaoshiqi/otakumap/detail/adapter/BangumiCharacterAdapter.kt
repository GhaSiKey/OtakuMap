package com.gaoshiqi.otakumap.detail.adapter

import android.app.Activity
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import com.gaoshiqi.image.loadWithOriginalRatio
import com.gaoshiqi.image.viewer.ImageViewerActivity
import com.gaoshiqi.otakumap.R
import com.gaoshiqi.otakumap.data.bean.BangumiCharacter
import com.gaoshiqi.otakumap.data.bean.firstImageUrl
import com.gaoshiqi.otakumap.utils.BangumiUtils

/**
 * Created by gaoshiqi
 * on 2025/6/22 15:48
 * email: gaoshiqi@bilibili.com
 */
class BangumiCharacterAdapter(
    private val context: Context,
    private val columnCount: Int
): RecyclerView.Adapter<BangumiCharacterAdapter.BangumiCharacterViewHolder>() {

    private var characters: List<BangumiCharacter> = emptyList()
    private val columnWidth: Int by lazy {
        val displayMetrics = context.resources.displayMetrics
        val screenWidth = displayMetrics.widthPixels
        val padding = (columnCount + 1) * 8 // 8dp padding between items
        (screenWidth - padding) / columnCount
    }

    fun updateList(list: List<BangumiCharacter>) {
        characters = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): BangumiCharacterViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(com.gaoshiqi.otakumap.R.layout.item_character, parent, false)
        return BangumiCharacterViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: BangumiCharacterViewHolder,
        position: Int
    ) {
        val character = characters[position]
        holder.bind(character, columnWidth)
    }

    override fun getItemCount(): Int {
        return characters.size
    }

    inner class BangumiCharacterViewHolder(itemView: View): RecyclerView.ViewHolder(itemView) {
        private val characterId: TextView = itemView.findViewById(com.gaoshiqi.otakumap.R.id.characterId)
        private val characterImage: ImageView = itemView.findViewById(com.gaoshiqi.otakumap.R.id.characterImage)
        private val characterName: TextView = itemView.findViewById(com.gaoshiqi.otakumap.R.id.characterName)
        private val characterActor: TextView = itemView.findViewById(com.gaoshiqi.otakumap.R.id.characterActor)

        fun bind(character: BangumiCharacter, columnWidth: Int) {
            characterId.text = context.getString(R.string.item_id_format, character.id.toString())
            characterName.text = character.name
            characterActor.text = character.actors.orEmpty().firstNotNullOfOrNull { it?.name }.orEmpty()

            characterImage.layoutParams.width = columnWidth
            characterImage.requestLayout()
            val images = character.images
            val imageUrl = images?.let { firstImageUrl(it.medium, it.large, it.small, it.grid) }
            // Rebinding an item with no image must clear the previous request and click target.
            characterImage.loadWithOriginalRatio(imageUrl, R.drawable.placeholder_cover, columnWidth)
            characterImage.contentDescription = imageUrl?.let {
                context.getString(R.string.character_image_description, character.name)
            }
            val largeImageUrl = firstImageUrl(images?.large, imageUrl)
            characterImage.setOnClickListener(if (largeImageUrl == null) null else View.OnClickListener {
                val activity = itemView.context as? Activity ?: return@OnClickListener
                ImageViewerActivity.startWithSharedElement(activity, largeImageUrl, characterImage)
            })
            characterImage.isClickable = largeImageUrl != null

            characterId.setOnClickListener {
                BangumiUtils.copyContentToClipboard(character.id.toString(), itemView.context)
                Toast.makeText(itemView.context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
            }
        }
    }
}