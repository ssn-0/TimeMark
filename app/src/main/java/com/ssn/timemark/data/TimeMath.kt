package com.ssn.timemark.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * 节点时间的统一计算口径：全部按「自然日」计算，不掺入时分秒。
 */
object TimeMath {

    data class Timing(
        /** 倒数日：下一次目标日；正计时：开始日 */
        val date: LocalDate,
        /** 倒数日：距目标日的天数（负数表示已过期）；正计时：已过天数（负数表示尚未开始） */
        val days: Long,
    )

    private val iso: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun parseDate(isoDate: String): LocalDate =
        runCatching { LocalDate.parse(isoDate, iso) }.getOrElse { LocalDate.now() }

    fun formatSolar(date: LocalDate): String =
        "%04d年%02d月%02d日".format(date.year, date.monthValue, date.dayOfMonth)

    fun formatIso(date: LocalDate): String = date.format(iso)

    /** 计算节点在 [today] 这一天的有效日期（处理每年 / 每月重复） */
    fun effectiveDate(node: TimeNode, today: LocalDate): LocalDate {
        val anchor = parseDate(node.anchorDate)
        if (node.kind == NodeKind.COUNT_UP) return anchor
        return when (node.repeat) {
            RepeatRule.NONE -> anchor
            RepeatRule.YEARLY -> when {
                node.calendar == CalendarMode.LUNAR && node.lunarMonth != null && node.lunarDay != null ->
                    LunarCalendar.nextOccurrence(node.lunarMonth, node.lunarDay, today)
                        ?: nextYearlySolar(anchor, today)

                else -> nextYearlySolar(anchor, today)
            }

            RepeatRule.MONTHLY -> nextMonthly(anchor, today)
        }
    }

    fun timing(node: TimeNode, today: LocalDate): Timing {
        val date = effectiveDate(node, today)
        val days = when (node.kind) {
            NodeKind.COUNTDOWN -> ChronoUnit.DAYS.between(today, date)
            NodeKind.COUNT_UP -> ChronoUnit.DAYS.between(date, today)
        }
        return Timing(date, days)
    }

    /** 公历每年重复：取今年或明年的对应月日（2 月 29 日在平年落到 2 月 28 日） */
    private fun nextYearlySolar(anchor: LocalDate, today: LocalDate): LocalDate {
        var year = today.year
        var candidate = dateInYear(year, anchor.monthValue, anchor.dayOfMonth)
        if (candidate.isBefore(today)) {
            year += 1
            candidate = dateInYear(year, anchor.monthValue, anchor.dayOfMonth)
        }
        return candidate
    }

    /** 公历每月重复：取本月或下月的对应日，小月自动取月末 */
    private fun nextMonthly(anchor: LocalDate, today: LocalDate): LocalDate {
        var ym = YearMonth.from(today)
        var candidate = ym.atDay(minOf(anchor.dayOfMonth, ym.lengthOfMonth()))
        if (candidate.isBefore(today)) {
            ym = ym.plusMonths(1)
            candidate = ym.atDay(minOf(anchor.dayOfMonth, ym.lengthOfMonth()))
        }
        return candidate
    }

    private fun dateInYear(year: Int, month: Int, day: Int): LocalDate {
        val safeMonth = month.coerceIn(1, 12)
        val length = YearMonth.of(year, safeMonth).lengthOfMonth()
        return LocalDate.of(year, safeMonth, minOf(day, length))
    }

    // ——— 详情页时间单位切换 ———

    /** 详情页大号时间可在「天 / 周 / 个月」之间切换 */
    enum class DisplayUnit(val label: String) {
        DAYS("天"),
        WEEKS("周"),
        MONTHS("个月"),
    }

    data class UnitPart(val value: Long, val unit: String)

    /**
     * 把一个自然日跨度拆成指定单位的若干部分：
     * - 天：[12 天]
     * - 周：[1 周, 5 天]（整周时只显示周；不足一周只显示天）
     * - 个月：[13 个月, 22 天]（按 30 天近似；不足一个月只显示天）
     */
    fun breakdown(days: Long, unit: DisplayUnit): List<UnitPart> {
        val d = abs(days)
        return when (unit) {
            DisplayUnit.DAYS -> listOf(UnitPart(d, "天"))
            DisplayUnit.WEEKS -> {
                val w = d / 7
                val r = d % 7
                buildList {
                    if (w > 0) add(UnitPart(w, "周"))
                    if (r > 0 || w == 0L) add(UnitPart(r, "天"))
                }
            }

            DisplayUnit.MONTHS -> {
                val m = d / 30
                val r = d % 30
                if (m <= 0) {
                    listOf(UnitPart(r, "天"))
                } else {
                    buildList {
                        add(UnitPart(m, "个月"))
                        if (r > 0) add(UnitPart(r, "天"))
                    }
                }
            }
        }
    }

    /** 把拆分结果拼成一行文字，例如「1周 5天」 */
    fun breakdownText(days: Long, unit: DisplayUnit): String =
        breakdown(days, unit).joinToString(" ") { "${it.value}${it.unit}" }

    // ——— 时光随笔的相对时间标注 ———

    /**
     * 随笔相对节点的标签：
     * - 倒数日以目标日为参照：出发前 12 天 / 出发当天 / 出发后 3 天；
     *   生日 / 纪念日 / 考试用各自的类型名（生日前 12 天 / 考试当天），旅行与自定义沿用「出发」；
     * - 正计时以开始日为参照：第 13 天 / 开始当天 / 开始前 2 天。
     */
    fun relativeToAnchor(node: TimeNode, noteDate: LocalDate): String {
        return if (node.kind == NodeKind.COUNTDOWN) {
            val target = effectiveDate(node, noteDate)
            val diff = ChronoUnit.DAYS.between(noteDate, target)
            val prefix = when (node.category) {
                NodeCategory.BIRTHDAY, NodeCategory.ANNIVERSARY, NodeCategory.EXAM -> node.category.label
                else -> "出发"
            }
            when {
                diff > 0 -> "${prefix}前 $diff 天"
                diff == 0L -> "${prefix}当天"
                else -> "${prefix}后 ${-diff} 天"
            }
        } else {
            val start = parseDate(node.anchorDate)
            val diff = ChronoUnit.DAYS.between(start, noteDate)
            when {
                diff > 0 -> "第 ${diff + 1} 天"
                diff == 0L -> "开始当天"
                else -> "开始前 ${-diff} 天"
            }
        }
    }

    /** 节点创建日期（本地时区）。注意：创建日与要纪念 / 出发的目标日是两个不同的日子 */
    fun createdDate(node: TimeNode, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(node.createdAt).atZone(zone).toLocalDate()

    /**
     * 创建信息小字：创建于 2026年12月15日 · 出发前 12 天
     * 相对标签沿用随笔口径：倒数日看目标日，正计时看开始日。
     */
    fun createdLabel(node: TimeNode, zone: ZoneId = ZoneId.systemDefault()): String {
        val created = createdDate(node, zone)
        return "创建于 ${formatSolar(created)} · ${relativeToAnchor(node, created)}"
    }

    /** 随笔记录时刻的展示文案：今天 15:40 / 昨天 09:20 / 11月27日 / 2025年6月20日 */
    fun noteDateLabel(
        createdAtMillis: Long,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val dt = Instant.ofEpochMilli(createdAtMillis).atZone(zone).toLocalDateTime()
        val date = dt.toLocalDate()
        return when {
            date == today -> "今天 %02d:%02d".format(dt.hour, dt.minute)
            date == today.minusDays(1) -> "昨天 %02d:%02d".format(dt.hour, dt.minute)
            date.year == today.year -> "${date.monthValue}月${date.dayOfMonth}日"
            else -> "${date.year}年${date.monthValue}月${date.dayOfMonth}日"
        }
    }
}
