package com.ssn.timemark

import com.ssn.timemark.data.CalendarMode
import com.ssn.timemark.data.LunarCalendar
import com.ssn.timemark.data.NodeKind
import com.ssn.timemark.data.RepeatRule
import com.ssn.timemark.data.SampleData
import com.ssn.timemark.data.TimeMath
import com.ssn.timemark.data.TimeNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class TimeMathTest {

    private fun countdown(
        anchor: String,
        repeat: RepeatRule = RepeatRule.NONE,
        calendar: CalendarMode = CalendarMode.SOLAR,
        lunarMonth: Int? = null,
        lunarDay: Int? = null,
    ) = TimeNode(
        id = "t",
        title = "测试",
        kind = NodeKind.COUNTDOWN,
        anchorDate = anchor,
        calendar = calendar,
        lunarMonth = lunarMonth,
        lunarDay = lunarDay,
        repeat = repeat,
    )

    @Test
    fun countdown_countsNaturalDays() {
        val today = LocalDate.of(2026, 12, 15)
        val timing = TimeMath.timing(countdown("2026-12-27"), today)
        assertEquals(12L, timing.days)
        assertEquals(LocalDate.of(2026, 12, 27), timing.date)

        val exam = TimeMath.timing(countdown("2027-02-18"), today)
        assertEquals(65L, exam.days)
    }

    @Test
    fun countUp_countsNaturalDays() {
        val today = LocalDate.of(2026, 12, 15)
        val node = TimeNode(
            id = "t",
            title = "在一起",
            kind = NodeKind.COUNT_UP,
            anchorDate = "2025-10-29",
        )
        val timing = TimeMath.timing(node, today)
        assertEquals(412L, timing.days)
        assertEquals(LocalDate.of(2025, 10, 29), timing.date)
    }

    @Test
    fun yearlySolar_rollsToNextYearAndHandlesLeapDay() {
        val anchor = "2027-03-15"
        assertEquals(
            LocalDate.of(2027, 3, 15),
            TimeMath.effectiveDate(countdown(anchor, RepeatRule.YEARLY), LocalDate.of(2026, 12, 15)),
        )
        assertEquals(
            LocalDate.of(2027, 3, 15),
            TimeMath.effectiveDate(countdown(anchor, RepeatRule.YEARLY), LocalDate.of(2027, 3, 15)),
        )
        assertEquals(
            LocalDate.of(2028, 3, 15),
            TimeMath.effectiveDate(countdown(anchor, RepeatRule.YEARLY), LocalDate.of(2027, 3, 20)),
        )
        assertEquals(
            LocalDate.of(2027, 2, 28),
            TimeMath.effectiveDate(countdown("2024-02-29", RepeatRule.YEARLY), LocalDate.of(2027, 1, 10)),
        )
    }

    @Test
    fun monthly_clampsToEndOfMonth() {
        val anchor = "2027-01-31"
        assertEquals(
            LocalDate.of(2027, 2, 28),
            TimeMath.effectiveDate(countdown(anchor, RepeatRule.MONTHLY), LocalDate.of(2027, 2, 1)),
        )
        assertEquals(
            LocalDate.of(2027, 3, 31),
            TimeMath.effectiveDate(countdown(anchor, RepeatRule.MONTHLY), LocalDate.of(2027, 3, 1)),
        )
        assertEquals(
            LocalDate.of(2027, 2, 28),
            TimeMath.effectiveDate(countdown(anchor, RepeatRule.MONTHLY), LocalDate.of(2027, 2, 28)),
        )
    }

    @Test
    fun lunarConversion_roundTrip() {
        val info = LunarCalendar.fromSolar(LocalDate.of(2026, 12, 15))
        assertEquals(2026, info.year)
        assertEquals(11, info.month)
        assertEquals(7, info.day)
        assertEquals("农历冬月初七", info.label)

        assertEquals(LocalDate.of(2026, 12, 27), LunarCalendar.toSolar(2026, 11, 19))
        assertEquals("冬月", LunarCalendar.monthName(11))
        assertEquals("十九", LunarCalendar.dayName(19))
        assertEquals("腊月", LunarCalendar.monthName(12))
        assertEquals("三十", LunarCalendar.dayName(30))
        // 小月没有三十：自动回退到廿九，而不是抛异常
        assertNotNull(LunarCalendar.toSolar(2026, 12, 30))
    }

    @Test
    fun yearlyLunar_rollsToNextLunarOccurrence() {
        val node = countdown(
            anchor = "2026-12-27",
            repeat = RepeatRule.YEARLY,
            calendar = CalendarMode.LUNAR,
            lunarMonth = 11,
            lunarDay = 19,
        )
        assertEquals(
            LocalDate.of(2026, 12, 27),
            TimeMath.effectiveDate(node, LocalDate.of(2026, 12, 15)),
        )
        assertEquals(
            LocalDate.of(2027, 12, 16),
            TimeMath.effectiveDate(node, LocalDate.of(2026, 12, 28)),
        )
    }

    @Test
    fun sampleData_matchesDesignNumbers() {
        val today = LocalDate.of(2026, 12, 15)
        val zone = ZoneId.of("Asia/Shanghai")
        val nodes = SampleData.build(today)
        assertEquals(5, nodes.size)

        val aurora = nodes.first { it.id == "sample-aurora" }
        assertTrue(aurora.pinned)
        assertEquals(12L, TimeMath.timing(aurora, today).days)
        assertEquals(6, aurora.checklist.size)
        assertEquals(4, aurora.checklistDone)
        assertEquals(2, aurora.notes.size)

        // 示例随笔的时间与照片对齐设计图：今天 15:40 的「出发前 12 天」+ 出发前 30 天
        val latest = aurora.notes.maxByOrNull { it.createdAt }!!
        assertEquals(2, latest.photos.size)
        val latestDate = Instant.ofEpochMilli(latest.createdAt).atZone(zone).toLocalDate()
        assertEquals(LocalDate.of(2026, 12, 15), latestDate)
        assertEquals("出发前 12 天", TimeMath.relativeToAnchor(aurora, latestDate))
        assertEquals("今天 15:40", TimeMath.noteDateLabel(latest.createdAt, today, zone))
        val older = aurora.notes.minByOrNull { it.createdAt }!!
        val olderDate = Instant.ofEpochMilli(older.createdAt).atZone(zone).toLocalDate()
        assertEquals(LocalDate.of(2026, 11, 27), olderDate)
        assertEquals("出发前 30 天", TimeMath.relativeToAnchor(aurora, olderDate))

        val together = nodes.first { it.id == "sample-together" }
        assertEquals(412L, TimeMath.timing(together, today).days)
        assertEquals(18, together.notes.size)
        assertEquals("2025年10月29日", TimeMath.formatSolar(TimeMath.parseDate(together.anchorDate)))

        val exam = nodes.first { it.id == "sample-exam" }
        assertEquals(65L, TimeMath.timing(exam, today).days)

        val mom = nodes.first { it.id == "sample-mom" }
        assertEquals("农历冬月十九", LunarCalendar.label(mom.lunarMonth!!, mom.lunarDay!!))
        assertEquals(12L, TimeMath.timing(mom, today).days)

        // 已归档的回忆只在长河与详情中出现
        val grad = nodes.first { it.id == "sample-graduation" }
        assertTrue(grad.archived)
        assertEquals(-178L, TimeMath.timing(grad, today).days)
        assertEquals(1, grad.notes.count { it.photos.isNotEmpty() })
    }

    @Test
    fun breakdown_switchesDaysWeeksMonths() {
        assertEquals(listOf(TimeMath.UnitPart(12, "天")), TimeMath.breakdown(12, TimeMath.DisplayUnit.DAYS))
        assertEquals(
            listOf(TimeMath.UnitPart(1, "周"), TimeMath.UnitPart(5, "天")),
            TimeMath.breakdown(12, TimeMath.DisplayUnit.WEEKS),
        )
        assertEquals("1周 5天", TimeMath.breakdownText(12, TimeMath.DisplayUnit.WEEKS))
        assertEquals("3周", TimeMath.breakdownText(21, TimeMath.DisplayUnit.WEEKS))
        assertEquals("5天", TimeMath.breakdownText(5, TimeMath.DisplayUnit.WEEKS))
        assertEquals("13个月 22天", TimeMath.breakdownText(412, TimeMath.DisplayUnit.MONTHS))
        assertEquals("12天", TimeMath.breakdownText(12, TimeMath.DisplayUnit.MONTHS))
        assertEquals("0天", TimeMath.breakdownText(0, TimeMath.DisplayUnit.WEEKS))
        // 负天数同样按跨度大小展示
        assertEquals("1周 5天", TimeMath.breakdownText(-12, TimeMath.DisplayUnit.WEEKS))
    }

    @Test
    fun relativeToAnchor_labelsCountdownAndCountUp() {
        val aurora = countdown("2026-12-27")
        assertEquals("出发前 12 天", TimeMath.relativeToAnchor(aurora, LocalDate.of(2026, 12, 15)))
        assertEquals("出发前 30 天", TimeMath.relativeToAnchor(aurora, LocalDate.of(2026, 11, 27)))
        assertEquals("出发当天", TimeMath.relativeToAnchor(aurora, LocalDate.of(2026, 12, 27)))
        assertEquals("出发后 3 天", TimeMath.relativeToAnchor(aurora, LocalDate.of(2026, 12, 30)))

        val together = TimeNode(
            id = "t2",
            title = "在一起",
            kind = NodeKind.COUNT_UP,
            anchorDate = "2026-12-15",
        )
        assertEquals("开始当天", TimeMath.relativeToAnchor(together, LocalDate.of(2026, 12, 15)))
        assertEquals("第 6 天", TimeMath.relativeToAnchor(together, LocalDate.of(2026, 12, 20)))
        assertEquals("开始前 5 天", TimeMath.relativeToAnchor(together, LocalDate.of(2026, 12, 10)))
    }

    @Test
    fun noteDateLabel_formatsTodayYesterdayAndDates() {
        val today = LocalDate.of(2026, 12, 15)
        val zone = ZoneId.of("Asia/Shanghai")
        fun millis(date: LocalDate, hour: Int, minute: Int): Long =
            date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

        assertEquals("今天 15:40", TimeMath.noteDateLabel(millis(today, 15, 40), today, zone))
        assertEquals("昨天 09:05", TimeMath.noteDateLabel(millis(today.minusDays(1), 9, 5), today, zone))
        assertEquals("11月27日", TimeMath.noteDateLabel(millis(LocalDate.of(2026, 11, 27), 19, 20), today, zone))
        assertEquals(
            "2025年6月20日",
            TimeMath.noteDateLabel(millis(LocalDate.of(2025, 6, 20), 12, 0), today, zone),
        )
    }
}
