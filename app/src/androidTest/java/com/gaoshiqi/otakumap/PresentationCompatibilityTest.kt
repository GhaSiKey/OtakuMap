package com.gaoshiqi.otakumap

import android.content.Context
import android.content.res.Configuration
import android.security.NetworkSecurityPolicy
import android.view.ContextThemeWrapper
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bumptech.glide.Glide
import com.bumptech.glide.load.Options
import com.bumptech.glide.load.model.GlideUrl
import com.gaoshiqi.otakumap.data.bean.BangumiCharacter
import com.gaoshiqi.otakumap.data.bean.SubjectSmall
import com.gaoshiqi.otakumap.data.bean.TrendingSubjectItem
import com.gaoshiqi.otakumap.detail.adapter.BangumiCharacterAdapter
import com.gaoshiqi.otakumap.schedule.adapter.BangumiAdapter
import com.gaoshiqi.otakumap.trending.AnimeTrendingAdapter
import com.gaoshiqi.otakumap.utils.BangumiUtils
import com.gaoshiqi.otakumap.utils.RequestError
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class PresentationCompatibilityTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext

    private fun localized(locale: Locale): Context {
        val config = Configuration(app.resources.configuration).apply { setLocale(locale) }
        return ContextThemeWrapper(app.createConfigurationContext(config), R.style.Theme_Bangumi)
    }

    @Test
    fun languageSwitchUpdatesLabelsPluralsAndErrors() {
        val en = localized(Locale.US)
        val zh = localized(Locale.SIMPLIFIED_CHINESE)
        assertEquals("Episode 9 · 10:52", BangumiUtils.episodeTime("9", "652", en))
        assertEquals("第9集 · 10:52", BangumiUtils.episodeTime("9", "652", zh))
        assertEquals("Other", BangumiUtils.episodeLabel(null, en))
        assertEquals("其他", BangumiUtils.episodeLabel("null", zh))
        assertEquals("EP10 ED", BangumiUtils.episodeLabel("EP10 ED", en))
        assertEquals("Episode 5 · 6:38", BangumiUtils.episodeTime("5", "6:38", en))
        assertEquals("第5集", BangumiUtils.episodeTime("5", "6:88", zh))
        assertEquals("更改收藏状态", zh.getString(R.string.collection_change_status))
        assertEquals("Change collection status", en.getString(R.string.collection_change_status))
        val deletePhotos = com.gaoshiqi.camera.R.plurals.camera_delete_selected_message
        assertEquals("Delete 1 selected photo?", en.resources.getQuantityString(deletePhotos, 1, 1))
        assertEquals("Delete 2 selected photos?", en.resources.getQuantityString(deletePhotos, 2, 2))
        assertEquals("1 location", en.resources.getQuantityString(R.plurals.point_count_format, 1, 1))
        assertEquals("2 locations", en.resources.getQuantityString(R.plurals.point_count_format, 2, 2))
        assertEquals("1 话", zh.resources.getQuantityString(R.plurals.detail_eps_format, 1, 1))
        val error = RequestError(R.string.load_failed, 403)
        assertEquals("Failed to load (HTTP 403)", error.text(en))
        assertEquals("加载失败（HTTP 403）", error.text(zh))
        assertEquals("Take photo", en.getString(com.gaoshiqi.camera.R.string.camera_take_photo))
        assertEquals("拍照", zh.getString(com.gaoshiqi.camera.R.string.camera_take_photo))
        assertTrue(BangumiUtils.convertCount(12000, en).contains("K"))
        assertTrue(BangumiUtils.convertCount(12000, zh).contains("万"))
    }

    @Test
    fun actualGlideRegistryUpgradesOldCoversWithoutMakingANetworkRequest() {
        assertFalse(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("lain.bgm.tv"))
        val path = "lain.bgm.tv/pic/cover/l/1c/b4/390200_Z9jPp.jpg?size=123"
        val registry = Glide.get(app).registry
        val keys = registry.getModelLoaders("http://$path").mapNotNull {
            it.buildLoadData("http://$path", 150, 210, Options())?.sourceKey
        }.filterIsInstance<GlideUrl>()
        assertTrue("No network model loader found", keys.isNotEmpty())
        keys.forEach { assertEquals("https://$path", it.cacheKey) }
    }

    @Test
    fun glideCorrectsAnitabiUrlsFromOldBookmarks() {
        val raw = "https://image.anitabi.cn/points/554779/aeacb502_1798302372385.webp&plan=h160"
        val keys = Glide.get(app).registry.getModelLoaders(raw).mapNotNull {
            it.buildLoadData(raw, 520, 293, Options())?.sourceKey
        }.filterIsInstance<GlideUrl>()
        assertTrue(keys.isNotEmpty())
        keys.forEach { assertEquals(raw.replace("&plan=", "?plan="), it.cacheKey) }
    }

    @Test
    fun incompleteRowsBindWithoutStaleActorsImagesOrNullLabels() {
        val context = localized(Locale.US)
        val gson = Gson()
        instrumentation.runOnMainSync {
            val parent = FrameLayout(context)
            val characters = BangumiCharacterAdapter(context, 3)
            val holder = characters.onCreateViewHolder(parent, 0)
            val actor = holder.itemView.findViewById<TextView>(R.id.characterActor)
            val image = holder.itemView.findViewById<ImageView>(R.id.characterImage)
            actor.text = "Previous voice actor"
            image.setOnClickListener { error("Previous picture listener was retained") }
            holder.bind(gson.fromJson("""{"id":1,"name":"A","type":1}""", BangumiCharacter::class.java), 100)
            assertTrue(actor.text.isEmpty())
            assertFalse(image.hasOnClickListeners())
            assertFalse(image.isClickable)

            val ranking = AnimeTrendingAdapter().onCreateViewHolder(parent, 0)
            ranking.bind(0, gson.fromJson("""{"subject":{"id":1,"name":"A"}}""", TrendingSubjectItem::class.java))
            assertEquals("N/A", ranking.itemView.findViewById<TextView>(R.id.tv_score).text.toString())
            val daily = BangumiAdapter().onCreateViewHolder(parent, 0)
            daily.setView(SubjectSmall(name = "A"))
            assertEquals("TBD", daily.airDate.text.toString())
            assertEquals("0 watching", daily.onDoing.text.toString())
            assertTrue(daily.sid.text.isEmpty())
        }
    }
}
