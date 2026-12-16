package com.ssn.timemark

import com.google.gson.Gson
import com.ssn.timemark.data.BackupManager
import com.ssn.timemark.data.NoteOrdering
import com.ssn.timemark.data.NodeKind
import com.ssn.timemark.data.PosterStyle
import com.ssn.timemark.data.ReminderPreset
import com.ssn.timemark.data.TimeNode
import com.ssn.timemark.data.TimeNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class NotesAndPosterTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun millisOf(text: String): Long =
        LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private fun note(id: String, at: String, pinned: Boolean = false, content: String = "随笔$id") =
        TimeNote(
            id = id,
            content = content,
            createdAt = millisOf(at),
            photos = emptyList(),
            pinned = pinned,
        )

    // ——— 随笔月分组与置顶 ———

    @Test
    fun noteOrdering_groupsByMonthDescendingAndPinsOnlyWithinMonth() {
        val notes = listOf(
            note("dec-old", "2026-12-05T10:00"),
            note("nov-pinned", "2026-11-20T10:00", pinned = true),
            note("dec-new", "2026-12-15T10:00"),
            note("dec-pinned", "2026-12-01T09:00", pinned = true),
        )
        val groups = NoteOrdering.group(notes, zone)
        assertEquals(listOf(2026 to 12, 2026 to 11), groups.map { it.year to it.month })
        assertEquals(listOf("2026 年 12 月", "2026 年 11 月"), groups.map { it.label })
        // 12 月：置顶的 dec-pinned 排在月内最前，其余按时间倒序
        assertEquals(listOf("dec-pinned", "dec-new", "dec-old"), groups[0].notes.map { it.id })
        // 11 月的置顶只属于 11 月
        assertEquals(listOf("nov-pinned"), groups[1].notes.map { it.id })
    }

    @Test
    fun noteOrdering_supportsMultiplePinsSortedByTime() {
        val notes = listOf(
            note("a", "2026-12-03T10:00"),
            note("pin1", "2026-12-10T10:00", pinned = true),
            note("pin2", "2026-12-12T10:00", pinned = true),
            note("b", "2026-12-20T10:00"),
        )
        assertEquals(
            listOf("pin2", "pin1", "b", "a"),
            NoteOrdering.orderWithinMonth(notes).map { it.id },
        )
    }

    @Test
    fun noteOrdering_photoGridColumns() {
        assertEquals(1, NoteOrdering.photoGridColumns(0))
        assertEquals(1, NoteOrdering.photoGridColumns(1))
        assertEquals(2, NoteOrdering.photoGridColumns(2))
        assertEquals(3, NoteOrdering.photoGridColumns(3))
        assertEquals(2, NoteOrdering.photoGridColumns(4))
        assertEquals(3, NoteOrdering.photoGridColumns(5))
        assertEquals(3, NoteOrdering.photoGridColumns(9))
        assertEquals(9, NoteOrdering.MAX_GRID_PHOTOS)
    }

    // ——— 随笔置顶的持久化与导出 ———

    @Test
    fun timeNote_pinnedDefaultsFalseAndSurvivesGson() {
        val gson = Gson()
        val oldJson = """{"id":"n1","content":"旧备份","createdAt":1,"photos":[]}"""
        assertFalse(gson.fromJson(oldJson, TimeNote::class.java).pinned)

        val pinned = TimeNote("n2", "置顶了", 2L, emptyList(), pinned = true)
        val restored = gson.fromJson(gson.toJson(pinned), TimeNote::class.java)
        assertTrue(restored.pinned)
        assertEquals("置顶了", restored.content)
    }

    @Test
    fun parsePayload_keepsPinnedFlag() {
        val json = """
            {"version":1,"exportedAt":123,"nodes":[
              {"id":"a","title":"毕业那天","kind":"COUNTDOWN","anchorDate":"2026-06-20",
               "notes":[
                 {"id":"n1","content":"置顶的","createdAt":1780000000000,"photos":[],"pinned":true},
                 {"id":"n2","content":"普通","createdAt":1779999999999,"photos":[]}
               ]}
            ]}
        """.trimIndent()
        val payload = BackupManager.parsePayload(json)
        val notes = payload.nodes.first().notes
        assertTrue(notes.first { it.id == "n1" }.pinned)
        assertFalse(notes.first { it.id == "n2" }.pinned)
    }

    @Test
    fun markdownExport_ordersPinnedFirstAndMarksIt() {
        val today = java.time.LocalDate.of(2026, 12, 15)
        val node = TimeNode(
            id = "a",
            title = "冰岛追极光",
            kind = NodeKind.COUNTDOWN,
            anchorDate = "2026-12-27",
            reminder = ReminderPreset.ONE_DAY,
            notes = listOf(
                note("new", "2026-12-14T10:00", content = "最新的一篇"),
                note("pin", "2026-11-20T10:00", pinned = true, content = "先记下的重点"),
            ),
        )
        val md = BackupManager.exportMarkdown(listOf(node), today, zone)
        assertTrue(md.contains("**📌 置顶 · "))
        assertTrue(md.indexOf("先记下的重点") < md.indexOf("最新的一篇"))
    }

    // ——— 长图样式 ———

    @Test
    fun posterStyle_fromKeyFallsBackToHand() {
        assertEquals(PosterStyle.HAND, PosterStyle.fromKey(null))
        assertEquals(PosterStyle.HAND, PosterStyle.fromKey(""))
        assertEquals(PosterStyle.HAND, PosterStyle.fromKey("unknown"))
        assertEquals(PosterStyle.HAND, PosterStyle.fromKey("hand"))
        assertEquals(PosterStyle.KRAFT, PosterStyle.fromKey("kraft"))
        assertEquals(PosterStyle.NIGHT, PosterStyle.fromKey("night"))
        assertEquals(PosterStyle.PLAIN, PosterStyle.fromKey("plain"))
        assertEquals(4, PosterStyle.entries.size)
        assertEquals(PosterStyle.entries.size, PosterStyle.entries.map { it.key }.toSet().size)
        assertTrue(PosterStyle.entries.all { it.label.isNotBlank() && it.fullName.isNotBlank() })
    }
}
