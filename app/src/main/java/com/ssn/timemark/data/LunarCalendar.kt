package com.ssn.timemark.data

import com.nlf.calendar.Lunar
import com.nlf.calendar.Solar
import java.time.LocalDate
import kotlin.math.abs

/**
 * 公历 / 农历转换封装（底层使用 6tail/lunar）。
 *
 * 说明：农历月 [LunarInfo.month] 为负数时表示闰月；界面目前只提供非闰月的十二个月。
 */
object LunarCalendar {

    private val monthNames = listOf(
        "正月", "二月", "三月", "四月", "五月", "六月",
        "七月", "八月", "九月", "十月", "冬月", "腊月",
    )
    private val digits = listOf("一", "二", "三", "四", "五", "六", "七", "八", "九", "十")

    data class LunarInfo(
        val year: Int,
        val month: Int,
        val day: Int,
        val monthName: String,
        val dayName: String,
    ) {
        val label: String get() = "农历${monthName}${dayName}"
    }

    fun monthName(month: Int): String {
        val m = abs(month)
        val base = monthNames.getOrElse(m - 1) { "${m}月" }
        return if (month < 0) "闰$base" else base
    }

    fun dayName(day: Int): String = when (day) {
        in 1..10 -> "初${digits[day - 1]}"
        in 11..19 -> "十${digits[day - 11]}"
        20 -> "二十"
        in 21..29 -> "廿${digits[day - 21]}"
        30 -> "三十"
        else -> day.toString()
    }

    fun label(month: Int, day: Int): String = "农历${monthName(month)}${dayName(day)}"

    /** 公历 → 农历 */
    fun fromSolar(date: LocalDate): LunarInfo {
        val lunar = Solar.fromYmd(date.year, date.monthValue, date.dayOfMonth).lunar
        return LunarInfo(
            year = lunar.year,
            month = lunar.month,
            day = lunar.day,
            monthName = monthName(lunar.month),
            dayName = dayName(lunar.day),
        )
    }

    /**
     * 农历（非闰月）→ 公历。
     * 若所选月份没有三十，自动回退到廿九，避免小月日期无法保存。
     */
    fun toSolar(lunarYear: Int, lunarMonth: Int, lunarDay: Int): LocalDate? {
        val month = if (lunarMonth > 0) lunarMonth else -lunarMonth
        val startDay = lunarDay.coerceIn(1, 30)
        for (day in startDay downTo minOf(startDay, 28)) {
            val solar = runCatching { Lunar.fromYmd(lunarYear, month, day).solar }.getOrNull() ?: continue
            return runCatching { LocalDate.of(solar.year, solar.month, solar.day) }.getOrNull()
        }
        return null
    }

    /**
     * 从 [from]（含）起，寻找下一次农历 [month]/[day] 所在的公历日期。
     * 用于农历生日等「每年重复」节点的下一次日期推算。
     */
    fun nextOccurrence(month: Int, day: Int, from: LocalDate): LocalDate? {
        var best: LocalDate? = null
        for (lunarYear in (from.year - 1)..(from.year + 2)) {
            val date = toSolar(lunarYear, abs(month), day) ?: continue
            if (!date.isBefore(from) && (best == null || date.isBefore(best))) {
                best = date
            }
        }
        return best
    }
}
