package com.gaoshiqi.otakumap.utils

import android.content.Context
import android.icu.text.CompactDecimalFormat
import com.gaoshiqi.otakumap.R
import com.gaoshiqi.otakumap.data.bean.BangumiDetail
import com.gaoshiqi.otakumap.widget.TagGroupView.Tag
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Created by gaoshiqi
 * on 2025/5/30 15:17
 * email: gaoshiqi@bilibili.com
 */
object BangumiUtils {

    /** Follow the UI locale (e.g. 12K / 1.2万), including after a locale change. */
    private val countFormats = ThreadLocal<Pair<Locale, CompactDecimalFormat>>()

    fun convertCount(count: Int, context: Context): String {
        val locale = context.resources.configuration.locales[0]
        val format = countFormats.get()?.takeIf { it.first == locale }?.second
            ?: CompactDecimalFormat.getInstance(locale, CompactDecimalFormat.CompactStyle.SHORT)
                .also { countFormats.set(locale to it) }
        return format.format(count.toLong())
    }

    fun formatScore(score: Double?, context: Context): String {
        if (score == null || !score.isFinite() || score <= 0) return context.getString(R.string.detail_no_score)
        return NumberFormat.getNumberInstance(context.resources.configuration.locales[0]).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 2
        }.format(score)
    }

    fun episodeLabel(episode: String?, context: Context): String = when {
        episode.isNullOrBlank() || episode == "null" -> context.getString(R.string.episode_other)
        episode.all { it in '0'..'9' } -> context.getString(R.string.episode_format, episode)
        else -> episode // MV, OP1, EP10 ED, etc.
    }

    private val episodeTimestamp = Regex("""[0-9]+:[0-5][0-9]""")

    fun episodeTime(episode: String?, seconds: String?, context: Context): String {
        val label = episodeLabel(episode, context)
        val time = seconds?.toIntOrNull()?.takeIf { it >= 0 }
        val timestamp = when {
            time != null -> String.format(Locale.ROOT, "%02d:%02d", time / 60, time % 60)
            seconds != null && episodeTimestamp.matches(seconds) -> seconds
            else -> return label
        }
        return context.getString(R.string.episode_with_time, label, timestamp)
    }

    /**
     * 获取今天是星期几
     * @return Int
     */
    fun getTodayWeekdayId(): Int {
        val calendar = Calendar.getInstance()
        // 注意：Calendar 周日=1，周一=2，需要转换
        var dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK) - 1
        if (dayOfWeek == 0) dayOfWeek = 7 // 周日
        return dayOfWeek
    }

    /**
     * 复制到剪贴板
     */
    fun copyContentToClipboard(content: String, context: Context) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val mClipData = android.content.ClipData.newPlainText("Label", content)
        cm.setPrimaryClip(mClipData)
    }

    fun getWeekdayName(weekdayId: Int, context: Context): String {
        return when (weekdayId) {
            1 -> context.getString(R.string.weekday_monday)
            2 -> context.getString(R.string.weekday_tuesday)
            3 -> context.getString(R.string.weekday_wednesday)
            4 -> context.getString(R.string.weekday_thursday)
            5 -> context.getString(R.string.weekday_friday)
            6 -> context.getString(R.string.weekday_saturday)
            7 -> context.getString(R.string.weekday_sunday)
            else -> ""
        }
    }

    fun getTags(data: BangumiDetail): List<Tag> {
        val tags = mutableListOf<Tag>()
        data.metaTags.orEmpty().filterNotNull().filter { it.isNotBlank() }.distinct().forEach { title ->
            tags.add(Tag(
                text = title,
                iconRes = com.gaoshiqi.otakumap.R.drawable.ic_vector_arrow_right
            ))
        }
        return tags
    }

    /**
     * 照章节的`type`条目收藏状态
     * 1 = 想看
     * 2 = 看过
     * 3 = 在看
     * 4 = 搁置
     * 5 = 抛弃
     */
    fun getCollectionStatus(type: Int, context: Context): String {
        return when (type) {
            1 -> context.getString(R.string.collection_wish)
            2 -> context.getString(R.string.collection_collect)
            3 -> context.getString(R.string.collection_doing)
            4 -> context.getString(R.string.collection_on_hold)
            5 -> context.getString(R.string.collection_dropped)
            else -> ""
        }
    }

    /**
     * subjectType
     * 1 = 书籍
     * 2 = 动画
     * 3 = 音乐
     * 4 = 游戏
     * 6 = 三次元
     */
    fun getSubjectTypeName(type: Int, context: Context): String {
        return when (type) {
            1 -> context.getString(R.string.subject_book)
            2 -> context.getString(R.string.subject_anime)
            3 -> context.getString(R.string.subject_music)
            4 -> context.getString(R.string.subject_game)
            6 -> context.getString(R.string.subject_real)
            else -> ""
        }
    }

    /**
     * 根据时间戳与当前时间的间隔返回不同的展示内容
     * @param timestamp 时间戳（单位：秒）
     * @return 格式化后的时间字符串
     */
    fun formatTimeByInterval(timestamp: Long, context: Context): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance()
        target.timeInMillis = timestamp * 1000 // 将秒转换为毫秒

        val diffInMillis = now.timeInMillis - target.timeInMillis
        val diffInMinutes = diffInMillis / (1000 * 60)
        val diffInHours = diffInMinutes / 60

        return when {
            diffInMinutes <= 0 -> context.getString(R.string.date_just_now)
            diffInMinutes < 60 -> context.getString(R.string.date_minutes_ago, diffInMinutes)
            diffInHours < 6 -> context.getString(R.string.date_hours_ago, diffInHours)
            isSameDay(now, target) -> context.getString(R.string.date_today)
            isPreviousDay(now, target) -> context.getString(R.string.date_yesterday)
            else -> DateFormat.getDateInstance(DateFormat.MEDIUM, context.resources.configuration.locales[0])
                .format(Date(target.timeInMillis))
        }
    }

    /**
     * 判断两个 Calendar 对象是否为同一天
     * @param cal1 第一个 Calendar 对象
     * @param cal2 第二个 Calendar 对象
     * @return 是否为同一天
     */
    private fun isSameDay(cal1: Calendar, cal2: Calendar): Boolean {
        return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
                cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR)
    }

    /**
     * 判断第二个 Calendar 对象是否为第一个 Calendar 对象的前一天
     * @param cal1 第一个 Calendar 对象
     * @param cal2 第二个 Calendar 对象
     * @return 是否为前一天
     */
    private fun isPreviousDay(cal1: Calendar, cal2: Calendar): Boolean {
        val temp = Calendar.getInstance()
        temp.timeInMillis = cal1.timeInMillis
        temp.add(Calendar.DAY_OF_YEAR, -1)
        return isSameDay(temp, cal2)
    }

}