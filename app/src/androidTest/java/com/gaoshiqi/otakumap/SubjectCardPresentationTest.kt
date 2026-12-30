package com.gaoshiqi.otakumap

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gaoshiqi.otakumap.data.bean.SearchSubject
import com.gaoshiqi.otakumap.data.bean.SubjectSmall
import com.gaoshiqi.otakumap.data.bean.TrendingSubjectItem
import com.gaoshiqi.otakumap.schedule.adapter.BangumiAdapter
import com.gaoshiqi.otakumap.search.adapter.SearchResultAdapter
import com.gaoshiqi.otakumap.trending.AnimeTrendingAdapter
import com.google.android.material.color.MaterialColors
import com.google.android.material.tabs.TabLayout
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SubjectCardPresentationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext

    @Test
    fun allListsClearAndRestoreTranslatedTitlesOnRebind() {
        instrumentation.runOnMainSync {
            val parent = FrameLayout(ContextThemeWrapper(app, R.style.Theme_Bangumi))
            val ranking = AnimeTrendingAdapter().onCreateViewHolder(parent, 0)
            val daily = BangumiAdapter().onCreateViewHolder(parent, 0)
            val search = SearchResultAdapter().onCreateViewHolder(parent, 0)
            val item = Gson().fromJson("""{"subject":{"id":1,"name":"A"}}""", TrendingSubjectItem::class.java)

            fun rebind(name: String, translation: String?, primary: String, secondary: String?) {
                ranking.bind(0, item.copy(subject = item.subject.copy(name = name, nameCN = translation)))
                daily.setView(SubjectSmall(name = name, nameCn = translation))
                search.setView(SearchSubject(name = name, nameCn = translation))
                for (row in listOf(ranking.itemView, daily.itemView, search.itemView)) {
                    assertEquals(primary, row.findViewById<TextView>(R.id.tv_title).text.toString())
                    val subtitle = row.findViewById<TextView>(R.id.tv_title_cn)
                    assertEquals(secondary.orEmpty(), subtitle.text.toString())
                    assertEquals(if (secondary == null) View.GONE else View.VISIBLE, subtitle.visibility)
                }
            }

            rebind("A", "甲", "A", "甲")
            rebind(" B ", "B", "B", null)
            rebind("　", "乙", "乙", null)
            rebind("", null, parent.context.getString(com.gaoshiqi.map.R.string.unknown_subject), null)
            rebind("C", "丙", "C", "丙")
        }
    }

    @Test
    fun detailTabsAndCardMetadataHaveReadableContrastInBothThemes() {
        instrumentation.runOnMainSync {
            for (mode in listOf(Configuration.UI_MODE_NIGHT_YES, Configuration.UI_MODE_NIGHT_NO)) {
                val config = Configuration(app.resources.configuration).apply {
                    uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
                }
                val context = ContextThemeWrapper(app.createConfigurationContext(config), R.style.Theme_Bangumi)
                val inflater = LayoutInflater.from(context)
                val parent = FrameLayout(context)
                val detail = inflater.inflate(R.layout.activity_bangumi_detail, parent, false)
                val schedule = inflater.inflate(R.layout.fragment_schedule, parent, false)
                val daily = inflater.inflate(R.layout.item_bangumi_card, parent, false)
                val ranking = inflater.inflate(R.layout.item_trending_card, parent, false)
                val surface = MaterialColors.getColor(detail, com.google.android.material.R.attr.colorSurface)
                fun checkContrast(text: Int, background: Int = surface) {
                    val ratio = ColorUtils.calculateContrast(text, background)
                    assertTrue("mode=$mode: ${Integer.toHexString(text)} contrast $ratio", ratio >= 4.5)
                }
                checkContrast(detail.findViewById<TextView>(R.id.bangumi_air_date).currentTextColor)
                checkContrast(detail.findViewById<TextView>(R.id.bangumi_score).currentTextColor)
                checkContrast(requireNotNull(detail.findViewById<TabLayout>(R.id.tab_layout).tabTextColors).defaultColor)
                checkContrast(requireNotNull(schedule.findViewById<TabLayout>(R.id.tabLayout).tabTextColors).defaultColor)
                checkContrast(daily.findViewById<TextView>(R.id.tv_sid).currentTextColor)
                checkContrast(ranking.findViewById<TextView>(R.id.tv_info).currentTextColor)
                val id = ranking.findViewById<TextView>(R.id.tv_sid)
                val scrim = requireNotNull((id.background as GradientDrawable).color).defaultColor
                checkContrast(id.currentTextColor, ColorUtils.compositeColors(scrim, Color.WHITE))
            }
        }
    }
}
