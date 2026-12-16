package com.ssn.timemark.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * 事件类型：在「倒数日 / 正计时」之外，给节点一个语义身份。
 * 选择类型时会带出默认的时间方向、重复周期与名称模板，部分类型还有专属字段（如生日的备忘）。
 * 旧节点与未指定类型的节点统一归为 [CUSTOM]，界面保持原样。
 */
enum class NodeCategory(
    val key: String,
    /** 短名：表单 chips、徽标、标签提示 */
    val label: String,
    /** 长名：提示文案、导出 */
    val fullName: String,
    /** 长图顶部的英文小字，自定义类型为空 */
    val englishName: String,
    /** 名称模板（生日会按对方姓名生成「xx的生日」） */
    val titleTemplate: String,
    val defaultKind: NodeKind,
    val defaultRepeat: RepeatRule,
    /** 时间方向是否允许用户切换；false 时固定为 [defaultKind] */
    val kindSwitchable: Boolean,
    /** 表单里选中该类型后的一行规则提示 */
    val hint: String,
) {
    BIRTHDAY(
        key = "birthday",
        label = "生日",
        fullName = "生日",
        englishName = "BIRTHDAY",
        titleTemplate = "生日",
        defaultKind = NodeKind.COUNTDOWN,
        defaultRepeat = RepeatRule.YEARLY,
        kindSwitchable = false,
        hint = "倒数日 · 默认每年重复，可手动关闭",
    ),
    ANNIVERSARY(
        key = "anniversary",
        label = "纪念日",
        fullName = "纪念日",
        englishName = "ANNIVERSARY",
        titleTemplate = "我们的纪念日",
        defaultKind = NodeKind.COUNTDOWN,
        defaultRepeat = RepeatRule.NONE,
        kindSwitchable = true,
        hint = "默认倒数，可切换为正计时 · 重复默认关闭",
    ),
    JOIN(
        key = "join",
        label = "入职日",
        fullName = "入职日",
        englishName = "WORK",
        titleTemplate = "入职日",
        defaultKind = NodeKind.COUNT_UP,
        defaultRepeat = RepeatRule.NONE,
        kindSwitchable = true,
        hint = "默认正计时，可切换为倒数 · 重复默认关闭",
    ),
    EXAM(
        key = "exam",
        label = "考试",
        fullName = "考试 · 重要事件",
        englishName = "EXAM",
        titleTemplate = "重要考试",
        defaultKind = NodeKind.COUNTDOWN,
        defaultRepeat = RepeatRule.NONE,
        kindSwitchable = false,
        hint = "倒数日 · 重复默认关闭，可手动开启",
    ),
    TRAVEL(
        key = "travel",
        // 用「旅行计划」而非「旅行」，与预设标签「旅行」在视觉与措辞上区分开
        label = "旅行计划",
        fullName = "旅行计划",
        englishName = "TRAVEL",
        titleTemplate = "旅行计划",
        defaultKind = NodeKind.COUNTDOWN,
        defaultRepeat = RepeatRule.NONE,
        kindSwitchable = false,
        hint = "倒数日 · 重复默认关闭，可手动开启",
    ),
    CUSTOM(
        key = "custom",
        label = "自定义",
        fullName = "自定义",
        englishName = "",
        titleTemplate = "",
        defaultKind = NodeKind.COUNTDOWN,
        defaultRepeat = RepeatRule.NONE,
        kindSwitchable = true,
        hint = "倒数日或正计时自由切换，内容全部自行填写",
    );

    val isBirthday: Boolean get() = this == BIRTHDAY
    val isCustom: Boolean get() = this == CUSTOM

    companion object {
        fun fromKey(key: String?): NodeCategory = entries.firstOrNull { it.key == key } ?: CUSTOM
    }
}

/** 独立于事件类型的标签：用于分组与筛选 */
object NodeTags {

    val PRESETS = listOf("家人", "好友", "恋人", "个人", "工作", "学习", "旅行")

    const val MAX_COUNT = 5
    const val MAX_LENGTH = 8

    /** 规范化标签列表：去空白、去重、单个不超过 8 字、最多 5 个 */
    fun sanitize(raw: List<String>?): List<String> {
        if (raw == null) return emptyList()
        return raw.asSequence()
            .filterNotNull()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { if (it.length > MAX_LENGTH) it.take(MAX_LENGTH) else it }
            .distinct()
            .take(MAX_COUNT)
            .toList()
    }

    /** 点选标签：已选则移除；未选且未满上限时加入；超出长度会被截断 */
    fun toggle(current: List<String>, tag: String): List<String> {
        val clean = tag.trim().let { if (it.length > MAX_LENGTH) it.take(MAX_LENGTH) else it }
        if (clean.isEmpty()) return current
        val list = sanitize(current)
        return when {
            clean in list -> list - clean
            list.size >= MAX_COUNT -> list
            else -> list + clean
        }
    }

    /** 所有已有节点用到过的标签：预设顺序在前，自定义标签按首次出现顺序排在后面 */
    fun usedTags(nodes: List<TimeNode>): List<String> {
        val used = nodes.flatMap { it.tags }.distinct()
        return PRESETS.filter { it in used } + used.filter { it !in PRESETS }
    }

    /** 标签选择弹窗的候选：预设 + 已有标签 + 当前已选（去重） */
    fun candidates(knownTags: List<String>, selected: List<String>): List<String> {
        val all = PRESETS + knownTags + selected
        return all.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()
    }
}

/**
 * 事件类型与生日的纯逻辑规则（便于单元测试）。
 */
object NodeMeta {

    /** 生日自动标题：填了姓名用「xx的生日」，否则用「生日」 */
    fun birthdayTitle(person: String?): String {
        val name = person?.trim().orEmpty()
        return if (name.isEmpty()) "生日" else "${name}的生日"
    }

    /** 某个类型对应的名称模板 */
    fun templateTitle(category: NodeCategory, person: String? = null): String =
        if (category.isBirthday) birthdayTitle(person) else category.titleTemplate

    /**
     * 切换事件类型：
     * - 套用新类型默认的时间方向（若变为正计时且日期在未来，开始日回落到今天）；
     * - 套用新类型默认的重复周期（生日默认每年，其余默认不重复）；
     * - 名称仍为空或仍是旧类型的模板时替换为新模板；手动改过的名称保持不动。
     */
    fun selectCategory(draft: NodeDraft, category: NodeCategory, today: LocalDate): NodeDraft {
        if (draft.category == category) return draft
        val oldTemplate = templateTitle(draft.category, draft.birthdayPerson)
        val titleIsAuto = draft.title.isBlank() || draft.title == oldTemplate
        val newTitle = if (titleIsAuto) templateTitle(category, draft.birthdayPerson) else draft.title

        var updated = draft.copy(
            category = category,
            title = newTitle,
            kind = category.defaultKind,
            repeat = category.defaultRepeat,
        )
        // 变为正计时且原日期在未来：以今天作为开始日（与手动切到正计时的规则一致）
        if (updated.kind == NodeKind.COUNT_UP && updated.date.isAfter(today)) {
            updated = updated.withDate(today)
        }
        return updated
    }

    /** 修改生日「对方姓名」：若标题仍是自动生成的值，跟随更新为「xx的生日」 */
    fun updateBirthdayPerson(draft: NodeDraft, person: String): NodeDraft {
        val updated = draft.copy(birthdayPerson = person)
        if (!draft.category.isBirthday) return updated
        val oldAuto = birthdayTitle(draft.birthdayPerson)
        val wasAuto = draft.title.isBlank() || draft.title == oldAuto
        return if (wasAuto) updated.copy(title = birthdayTitle(person)) else updated
    }

    // ——— 生日日期与「本月生日」 ———

    /** 生日在 [year] 这一公历年的对应日期（农历生日按当年农历换算；腊月可能落在年初） */
    fun birthdayDateInYear(node: TimeNode, year: Int): LocalDate? {
        if (node.calendar == CalendarMode.LUNAR && node.lunarMonth != null && node.lunarDay != null) {
            val month = abs(node.lunarMonth)
            // 优先取「农历 year 年」的生日；冬月、腊月遇闰年可能被推到次年年初
            val sameLunarYear = LunarCalendar.toSolar(year, month, node.lunarDay)
            if (sameLunarYear != null && sameLunarYear.year == year) return sameLunarYear
            // 落在次年 → 该公历年内的生日是「农历 year-1 年」那次（年初）
            return LunarCalendar.toSolar(year - 1, month, node.lunarDay)?.takeIf { it.year == year }
        }
        val anchor = TimeMath.parseDate(node.anchorDate)
        return dateInYear(year, anchor.monthValue, anchor.dayOfMonth)
    }

    /** 从 [today]（含）起下一次生日的公历日期；与是否开启年重复无关 */
    fun nextBirthday(node: TimeNode, today: LocalDate): LocalDate? {
        if (node.calendar == CalendarMode.LUNAR && node.lunarMonth != null && node.lunarDay != null) {
            return LunarCalendar.nextOccurrence(abs(node.lunarMonth), node.lunarDay, today)
        }
        val anchor = TimeMath.parseDate(node.anchorDate)
        val thisYear = dateInYear(today.year, anchor.monthValue, anchor.dayOfMonth)
        return if (thisYear.isBefore(today)) dateInYear(today.year + 1, anchor.monthValue, anchor.dayOfMonth) else thisYear
    }

    /** 下一个生日时将满的岁数（填了出生年份且数值合理时才返回） */
    fun ageOnNextBirthday(node: TimeNode, today: LocalDate): Int? {
        val birthYear = node.birthYear ?: return null
        val next = nextBirthday(node, today) ?: return null
        val age = next.year - birthYear
        return age.takeIf { it in 1..150 }
    }

    data class MonthBirthday(
        val node: TimeNode,
        /** 落在本月内的公历日期 */
        val date: LocalDate,
        /** 与今天的天数差：>0 还有几天，0 今天，<0 已过几天 */
        val days: Long,
        val displayName: String,
        /** 今年生日时的岁数（填了出生年份才有） */
        val age: Int?,
    )

    /**
     * 本月生日汇总：只看类型为「生日」且未归档的节点，与是否开启年重复无关。
     * 按本月内的日期升序排列。
     */
    fun birthdaysInMonth(nodes: List<TimeNode>, today: LocalDate): List<MonthBirthday> {
        val month = today.monthValue
        return nodes.asSequence()
            .filter { it.category.isBirthday && !it.archived }
            .mapNotNull { node ->
                val date = birthdayDateInYear(node, today.year) ?: return@mapNotNull null
                if (date.monthValue != month) return@mapNotNull null
                val age = node.birthYear?.let { birth -> (today.year - birth).takeIf { it in 1..150 } }
                MonthBirthday(
                    node = node,
                    date = date,
                    days = ChronoUnit.DAYS.between(today, date),
                    displayName = node.birthdayPerson?.trim()?.takeIf { it.isNotEmpty() } ?: node.title,
                    age = age,
                )
            }
            .sortedWith(compareBy<MonthBirthday> { it.date }.thenBy { it.node.title })
            .toList()
    }

    /** 本月生日卡片上的剩余天数文案：还有 N 天 / 就是今天 / 已过 N 天 */
    fun birthdayCountdownLabel(days: Long): String = when {
        days > 0 -> "还有 $days 天"
        days == 0L -> "就是今天"
        else -> "已过 ${-days} 天"
    }

    private fun dateInYear(year: Int, month: Int, day: Int): LocalDate {
        val safeMonth = month.coerceIn(1, 12)
        val length = YearMonth.of(year, safeMonth).lengthOfMonth()
        return LocalDate.of(year, safeMonth, minOf(day, length))
    }
}

/** 日期修改时同步农历字段的小工具（供表单与规则共用） */
fun NodeDraft.withDate(newDate: LocalDate): NodeDraft {
    return if (calendar == CalendarMode.LUNAR) {
        val info = LunarCalendar.fromSolar(newDate)
        copy(
            date = newDate,
            lunarYear = info.year,
            lunarMonth = abs(info.month),
            lunarDay = info.day,
        )
    } else {
        copy(date = newDate)
    }
}
