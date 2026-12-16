package com.ssn.timemark.data

import androidx.compose.ui.graphics.Color
import java.time.LocalDate

/** 节点类型：倒数日 / 正计时 */
enum class NodeKind(val label: String) {
    COUNTDOWN("倒数日"),
    COUNT_UP("正计时"),
}

/** 重复周期 */
enum class RepeatRule(val label: String, val suffix: String) {
    NONE("不重复", ""),
    YEARLY("每年", "每年重复"),
    MONTHLY("每月", "每月重复"),
}

/** 日期记录的历法 */
enum class CalendarMode(val label: String) {
    SOLAR("公历"),
    LUNAR("农历"),
}

/** 五种低饱和情绪色标 */
enum class MoodTone(val label: String, private val argb: Long) {
    APRICOT("暖杏", 0xFFE6A17C),
    MIST("雾霾蓝", 0xFF9FB6C9),
    SAGE("鼠尾草绿", 0xFFA8BFA3),
    LAVENDER("淡紫", 0xFFB9A8CF),
    CLAY("陶土红", 0xFFCE8B7E);

    val color: Color get() = Color(argb)
}

/** 提醒规则：当天 / 提前 1 天 / 提前 3 天，默认 09:00 触发 */
enum class ReminderPreset(val label: String, val advanceDays: Int, val hour: Int = 9, val minute: Int = 0) {
    NONE("不提醒", -1),
    SAME_DAY("当天 09:00", 0),
    ONE_DAY("提前 1 天 · 当天 09:00", 1),
    THREE_DAYS("提前 3 天 · 当天 09:00", 3),
}

data class ChecklistItem(
    val id: String,
    val text: String,
    val done: Boolean = false,
)

data class TimeNote(
    val id: String,
    val content: String,
    /** 记录时刻，毫秒时间戳 */
    val createdAt: Long,
    /** 本地压缩照片文件绝对路径 */
    val photos: List<String> = emptyList(),
    /** 是否置顶：可置顶多条，仅在所属月份内排最前 */
    val pinned: Boolean = false,
)

/**
 * 一个被安放的时间节点。
 *
 * - 倒数日：[anchorDate] 是目标日（农历节点保存换算后的公历日期），重复规则会在每次计算时推算下一次日期。
 * - 正计时：[anchorDate] 是开始日。
 * - 农历节点额外保存 [lunarMonth] / [lunarDay]，用于每年重复时的农历推算与中文展示。
 */
data class TimeNode(
    val id: String,
    val title: String,
    val kind: NodeKind,
    val anchorDate: String,
    val calendar: CalendarMode = CalendarMode.SOLAR,
    val lunarMonth: Int? = null,
    val lunarDay: Int? = null,
    val repeat: RepeatRule = RepeatRule.NONE,
    val reminder: ReminderPreset = ReminderPreset.ONE_DAY,
    val mood: MoodTone = MoodTone.APRICOT,
    val pinned: Boolean = false,
    val coverPath: String? = null,
    val coverPreset: String? = null,
    val checklist: List<ChecklistItem> = emptyList(),
    val notes: List<TimeNote> = emptyList(),
    val archived: Boolean = false,
    val completedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** 事件类型：生日 / 纪念日 / 入职日 / 考试 / 旅行 / 自定义（旧节点默认自定义） */
    val category: NodeCategory = NodeCategory.CUSTOM,
    /** 独立标签：用于分组与筛选，最多 5 个、每个不超过 8 字 */
    val tags: List<String> = emptyList(),
    /** 生日专属备忘（仅 category == BIRTHDAY 时展示）：对方姓名 / 喜好 / 忌口与过敏 */
    val birthdayPerson: String? = null,
    val birthdayLikes: String? = null,
    val birthdayAvoid: String? = null,
    /** 生日选填的出生年份，用来显示「将满 N 岁」 */
    val birthYear: Int? = null,
) {
    val checklistDone: Int get() = checklist.count { it.done }
    val isBirthday: Boolean get() = category.isBirthday
}

/** 「新建节点」抽屉里的编辑草稿 */
data class NodeDraft(
    val kind: NodeKind = NodeKind.COUNTDOWN,
    val title: String = "",
    val date: LocalDate = LocalDate.now().plusDays(90),
    val calendar: CalendarMode = CalendarMode.SOLAR,
    val lunarYear: Int? = null,
    val lunarMonth: Int? = null,
    val lunarDay: Int? = null,
    val mood: MoodTone = MoodTone.APRICOT,
    val repeat: RepeatRule = RepeatRule.NONE,
    val reminder: ReminderPreset = ReminderPreset.ONE_DAY,
    val pinned: Boolean = false,
    val coverPath: String? = null,
    val category: NodeCategory = NodeCategory.CUSTOM,
    val tags: List<String> = emptyList(),
    val birthdayPerson: String = "",
    val birthdayLikes: String = "",
    val birthdayAvoid: String = "",
    val birthYear: Int? = null,
)
