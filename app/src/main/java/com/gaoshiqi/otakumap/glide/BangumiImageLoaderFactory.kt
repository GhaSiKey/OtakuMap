package com.gaoshiqi.otakumap.glide

import com.bumptech.glide.load.Options
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.ModelLoader
import com.bumptech.glide.load.model.MultiModelLoaderFactory
import com.bumptech.glide.load.model.stream.HttpGlideUrlLoader
import com.gaoshiqi.otakumap.utils.normalizeAnitabiThumbnail
import java.io.InputStream

/** Only upgrade the known legacy Bangumi image host. Preserve escaped paths and queries. */
internal fun upgradeBangumiImageUrl(url: String): String = when {
    url.startsWith("http://lain.bgm.tv/", ignoreCase = true) -> "https" + url.substring(4)
    url.startsWith("http://lain.bgm.tv:80/", ignoreCase = true) ->
        "https://lain.bgm.tv/" + url.substringAfter(":80/")
    else -> url
}

/** View, Compose, downloads and old Room records all pass through this Glide network loader. */
internal class BangumiImageLoaderFactory : HttpGlideUrlLoader.Factory() {
    override fun build(multiFactory: MultiModelLoaderFactory): ModelLoader<GlideUrl, InputStream> {
        val delegate = super.build(multiFactory)
        return object : ModelLoader<GlideUrl, InputStream> by delegate {
            override fun buildLoadData(
                model: GlideUrl,
                width: Int,
                height: Int,
                options: Options
            ): ModelLoader.LoadData<InputStream>? {
                // Also repair links from bookmarks saved before the API fix.
                val url = normalizeAnitabiThumbnail(upgradeBangumiImageUrl(model.cacheKey))
                val request = if (url == model.cacheKey) model else GlideUrl(url) { model.headers }
                return delegate.buildLoadData(request, width, height, options)
            }
        }
    }
}
