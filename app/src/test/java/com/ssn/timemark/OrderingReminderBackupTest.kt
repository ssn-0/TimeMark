package com.ssn.timemark

import com.ssn.timemark.data.BackupManager
import com.ssn.timemark.data.ChecklistItem
import com.ssn.timemark.data.NodeKind
import com.ssn.timemark.data.NodeOrdering
import com.ssn.timemark.data.ReminderPlanner
import com.ssn.timemark.data.ReminderPreset
import com.ssn.timemark.data.RepeatRule
import com.ssn.timemark.data.TimeNode
import com.ssn.timemark.data.TimeNote
import com.ssn.timemark.data.TimeMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class OrderingReminderBackupTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun countdown(
        id: String,
        anchor: String,
        repeat: RepeatRule = RepeatRule.NONE,
        reminder: ReminderPreset = ReminderPreset.ONE_DAY,
        createdAt: Long = 0L,
        archived: Boolean = false,
    ) = TimeNode(
        id = id,
        title = "节点$id",
        kind = NodeKind.COUNTDOWN,
        anchorDate = anchor,
        repeat = repeat,
        reminder = reminder,
        createdAt = createdAt,
        archived = archived,
    )

    private fun millisOf(text: String): Long =
        LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    // ——— 排序 ———

    @Test
    fun orderRecent_sortsByDistanceThenCountdownThenCreatedAt() {
        val today = LocalDate.of(2026, 12, 15)
        val nodes = listOf(
            countdown("far", "2027-02-18"),               // +65
            countdown("soon", "2026-12-27", createdAt = 1L), // +12
            TimeNode(id = "started", title = "在一起", kind = NodeKind.COUNT_UP, anchorDate = "2025-10-29"), // -412
            TimeNode(id = "recentUp", title = "新开始", kind = NodeKind.COUNT_UP, anchorDate = "2026-12-03"), // -12
            countdown("yearly", "2026-12-27", repeat = RepeatRule.YEARLY, createdAt = 5L), // +12
        )
        val ordered = NodeOrdering.orderRecent(nodes, today).map { it.id }
        // +12 倒数日在前，其次 -12 正计时、+12 正计时（同距离倒数日优先），再按距离递增
        assertEquals(listOf("yearly", "soon", "recentUp", "far", "started"), ordered)
    }

    @Test
    fun search_matchesTitleChecklistAndNotesIgnoringCase() {
        val node = TimeNode(
            id = "a",
            title = "Iceland Trip",
            kind = NodeKind.COUNTDOWN,
            anchorDate = "2027-02-18",
            checklist = listOf(ChecklistItem("c", "预订极光团")),
            notes = listOf(TimeNote("n", "今天看了 Aurora 预报", 1L)),
        )
        val other = countdown("b", "2026-12-27")
        val all = listOf(node, other)

        assertTrue(NodeOrdering.matches(node, "iceland"))
        assertTrue(NodeOrdering.matches(node, "极光"))
        assertTrue(NodeOrdering.matches(node, "aurora"))
        assertFalse(NodeOrdering.matches(other, "极光"))
        assertEquals(all, NodeOrdering.search(all, "  "))
        assertEquals(listOf(node), NodeOrdering.search(all, "极光"))
        assertTrue(NodeOrdering.search(all, "不存在").isEmpty())
    }

    // ——— 提醒 ———

    @Test
    fun reminder_tilDayBeforeNineAndMessageMatchesDeliveryDay() {
        val node = countdown("a", "2026-12-27")
        val plan = ReminderPlanner.nextPlan(node, LocalDateTime.of(2026, 12, 15, 10, 0), zone)
        assertNotNull(plan)
        assertEquals(millisOf("2026-12-26T09:00"), plan!!.triggerAtMillis)
        assertTrue(plan.message.contains("还有 1 天"))
        assertTrue(plan.message.contains("节点a"))
    }

    @Test
    fun reminder_sameDayUsesTodayWording() {
        val node = countdown("a", "2026-12-15", reminder = ReminderPreset.SAME_DAY)
        val plan = ReminderPlanner.nextPlan(node, LocalDateTime.of(2026, 12, 15, 7, 30), zone)
        assertNotNull(plan)
        assertEquals(millisOf("2026-12-15T09:00"), plan!!.triggerAtMillis)
        assertTrue(plan.message.startsWith("今天就是"))
    }

    @Test
    fun reminder_noneArchivedAndPastAreSkipped() {
        val now = LocalDateTime.of(2026, 12, 15, 10, 0)
        assertNull(ReminderPlanner.nextPlan(countdown("a", "2026-12-27", reminder = ReminderPreset.NONE), now, zone))
        assertNull(ReminderPlanner.nextPlan(countdown("b", "2026-12-27", archived = true), now, zone))
        // 明天到期但提前 1 天提醒的时刻（今天 09:00）已过，且不重复 → 不再提醒
        assertNull(ReminderPlanner.nextPlan(countdown("c", "2026-12-16"), now, zone))
    }

    @Test
    fun reminder_repeatingRollsToNextOccurrence() {
        val now = LocalDateTime.of(2026, 12, 15, 10, 0)
        val node = countdown("a", "2026-12-16", repeat = RepeatRule.YEARLY, reminder = ReminderPreset.ONE_DAY)
        val plan = ReminderPlanner.nextPlan(node, now, zone)
        assertNotNull(plan)
        // 今年这一轮已经错过，顺延到 2027-12-16 的前一天 09:00
        assertEquals(millisOf("2027-12-15T09:00"), plan!!.triggerAtMillis)
    }

    @Test
    fun reminder_countUpUsesStartDate() {
        val node = TimeNode(
            id = "up",
            title = "新工作",
            kind = NodeKind.COUNT_UP,
            anchorDate = "2027-01-04",
            reminder = ReminderPreset.THREE_DAYS,
        )
        val plan = ReminderPlanner.nextPlan(node, LocalDateTime.of(2026, 12, 15, 10, 0), zone)
        assertNotNull(plan)
        assertEquals(millisOf("2027-01-01T09:00"), plan!!.triggerAtMillis)
        assertTrue(plan.message.contains("还有 3 天"))
    }

    @Test
    fun createdLabel_showsCreationDateAndRelativeToAnchor() {
        val countdownNode = countdown("a", "2026-12-27", createdAt = millisOf("2026-12-15T10:00"))
        assertEquals("创建于 2026年12月15日 · 出发前 12 天", TimeMath.createdLabel(countdownNode, zone))

        val countUpNode = TimeNode(
            id = "up",
            title = "毕业",
            kind = NodeKind.COUNT_UP,
            anchorDate = "2026-06-20",
            createdAt = millisOf("2026-06-18T09:00"),
        )
        assertEquals("创建于 2026年06月18日 · 开始前 2 天", TimeMath.createdLabel(countUpNode, zone))
    }

    // ——— 备份与导出 ———

    @Test
    fun parsePayload_rejectsInvalidBackups() {
        fun failsWith(json: String, keyword: String) {
            val error = runCatching { BackupManager.parsePayload(json) }.exceptionOrNull()
            assertTrue(error is BackupManager.ImportException)
            assertTrue(error!!.message.orEmpty().contains(keyword))
        }
        failsWith("", "空")
        failsWith("not-json", "无法解析")
        failsWith("""{"version":99,"nodes":[{"id":"a","title":"t","anchorDate":"2026-12-27"}]}""", "版本")
        failsWith("""{"version":1,"nodes":[]}""", "没有找到任何节点")
    }

    @Test
    fun parsePayload_restoresMissingFieldsWithDefaults() {
        val json = """
            {"version":1,"exportedAt":123,"nodes":[
              {"id":"a","title":"毕业那天","kind":"COUNTDOWN","anchorDate":"2026-06-20",
               "checklist":[{"id":"c1","text":"拍毕业照","done":true}],
               "notes":[{"id":"n1","content":"最后一堂课","createdAt":1780000000000,"photos":["preset:sunset"]}]}
            ],"photos":{"old":"abc"}}
        """.trimIndent()
        val payload = BackupManager.parsePayload(json)
        assertEquals(1, payload.nodes.size)
        assertEquals(1, payload.photos.size)
        val node = payload.nodes.first()
        assertEquals("毕业那天", node.title)
        assertEquals(1, node.checklist.size)
        assertTrue(node.checklist.first().done)
        assertFalse(node.archived)
        assertNotNull(node.reminder)
    }

    @Test
    fun markdownExport_containsChecklistNotesAndSummary() {
        val today = LocalDate.of(2026, 12, 15)
        val node = TimeNode(
            id = "a",
            title = "冰岛追极光",
            kind = NodeKind.COUNTDOWN,
            anchorDate = "2026-12-27",
            reminder = ReminderPreset.ONE_DAY,
            checklist = listOf(
                ChecklistItem("1", "办签证", done = true),
                ChecklistItem("2", "租车", done = false),
            ),
            notes = listOf(
                TimeNote("n1", "查了极光预报", 1780000000000L, listOf("preset:aurora")),
            ),
        )
        val md = BackupManager.exportMarkdown(listOf(node), today, zone)
        assertTrue(md.startsWith("# 时光节点 · 我的时间记录"))
        assertTrue(md.contains("## 冰岛追极光"))
        assertTrue(md.contains("还有 12 天"))
        assertTrue(md.contains("### 准备清单（1/2）"))
        assertTrue(md.contains("- [x] 办签证"))
        assertTrue(md.contains("- [ ] 租车"))
        assertTrue(md.contains("### 时光随笔（1 篇）"))
        assertTrue(md.contains("查了极光预报"))
        assertTrue(md.contains("含 1 张照片"))
    }
}
