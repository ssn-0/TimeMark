package com.ssn.timemark.data

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/**
 * 时光随笔的月分组与月内置顶排序（纯函数，便于单元测试）。
 *
 * 规则：
 * 1. 先按记录时间的年月分组，月份新的在前，组内保持记录时间倒序；
 * 2. 置顶可以置顶多条，但只在「所属月份内」排最前，不会跨月跑到别的月份前面。
 */
object NoteOrdering {

    data class MonthGroup(
        val year: Int,
        val month: Int,
        val label: String,
        val notes: List<TimeNote>,
    )

    fun monthLabel(year: Int, month: Int): String = "$year 年 $month 月"

    /** 单月内排序：置顶在前，其余保持记录时间倒序（置顶内部同样按时间倒序） */
    fun orderWithinMonth(notes: List<TimeNote>): List<TimeNote> =
        notes.sortedWith(
            compareByDescending<TimeNote> { it.pinned }.thenByDescending { it.createdAt },
        )

    /** 按月分组，月份倒序；每个月份内应用 [orderWithinMonth] */
    fun group(notes: List<TimeNote>, zone: ZoneId = ZoneId.systemDefault()): List<MonthGroup> {
        val grouped = notes.groupBy { note ->
            val date = Instant.ofEpochMilli(note.createdAt).atZone(zone).toLocalDate()
            YearMonth.of(date.year, date.month)
        }
        return grouped.entries
            .sortedByDescending { it.key }
            .map { (ym, list) ->
                MonthGroup(
                    year = ym.year,
                    month = ym.monthValue,
                    label = monthLabel(ym.year, ym.monthValue),
                    notes = orderWithinMonth(list),
                )
            }
    }

    /**
     * 随笔照片宫格列数：
     * 1 张满宽（1 列）、2 张并排、3 张一行、4 张 2×2、5–9 张按 3 列铺开。
     */
    fun photoGridColumns(count: Int): Int = when {
        count <= 1 -> 1
        count == 2 -> 2
        count == 3 -> 3
        count == 4 -> 2
        else -> 3
    }

    /** 宫格最多展示 9 张，更多时在最后一格盖「+N」遮罩 */
    const val MAX_GRID_PHOTOS = 9
}
