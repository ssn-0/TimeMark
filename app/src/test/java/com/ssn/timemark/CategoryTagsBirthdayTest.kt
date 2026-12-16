package com.ssn.timemark

import com.google.gson.Gson
import com.ssn.timemark.data.BackupManager
import com.ssn.timemark.data.CalendarMode
import com.ssn.timemark.data.NodeCategory
import com.ssn.timemark.data.NodeDraft
import com.ssn.timemark.data.NodeKind
import com.ssn.timemark.data.NodeMeta
import com.ssn.timemark.data.NodeOrdering
import com.ssn.timemark.data.NodeTags
import com.ssn.timemark.data.RepeatRule
import com.ssn.timemark.data.SampleData
import com.ssn.timemark.data.TimeMath
import com.ssn.timemark.data.TimeNode
import com.ssn.timemark.data.withDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CategoryTagsBirthdayTest {

    private val today = LocalDate.of(2026, 12, 15)
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun birthday(
        id: String = "b",
        title: String = "生日",
        anchor: String = "2026-12-27",
        calendar: CalendarMode = CalendarMode.SOLAR,
        lunarMonth: Int? = null,
        lunarDay: Int? = null,
        repeat: RepeatRule = RepeatRule.YEARLY,
        archived: Boolean = false,
        person: String? = null,
        birthYear: Int? = null,
    ) = TimeNode(
        id = id,
        title = title,
        kind = NodeKind.COUNTDOWN,
        anchorDate = anchor,
        calendar = calendar,
        lunarMonth = lunarMonth,
        lunarDay = lunarDay,
        repeat = repeat,
        archived = archived,
        category = NodeCategory.BIRTHDAY,
        birthdayPerson = person,
        birthYear = birthYear,
    )

    // ——— 事件类型 ———

    @Test
    fun category_fromKeyFallsBackToCustom() {
        assertEquals(NodeCategory.CUSTOM, NodeCategory.fromKey(null))
        assertEquals(NodeCategory.CUSTOM, NodeCategory.fromKey(""))
        assertEquals(NodeCategory.CUSTOM, NodeCategory.fromKey("unknown"))
        NodeCategory.entries.forEach { category ->
            assertEquals(category, NodeCategory.fromKey(category.key))
            assertTrue(category.label.isNotBlank())
        }
        assertEquals(6, NodeCategory.entries.size)
        assertTrue(NodeCategory.BIRTHDAY.defaultRepeat == RepeatRule.YEARLY)
        assertTrue(NodeCategory.BIRTHDAY.kindSwitchable.not())
        assertTrue(NodeCategory.EXAM.kindSwitchable.not())
        assertTrue(NodeCategory.TRAVEL.kindSwitchable.not())
        assertTrue(NodeCategory.ANNIVERSARY.kindSwitchable)
        assertTrue(NodeCategory.JOIN.kindSwitchable)
        assertTrue(NodeCategory.CUSTOM.kindSwitchable)
        // 类型短名与标签用词区分开：类型叫「旅行计划」，预设标签仍叫「旅行」
        assertEquals("旅行计划", NodeCategory.TRAVEL.label)
        assertTrue("旅行" in NodeTags.PRESETS)
    }

    @Test
    fun selectCategory_appliesDefaultsAndTitleTemplate() {
        val draft = NodeDraft(title = "", date = today.plusDays(90), category = NodeCategory.CUSTOM)
        val birthdayDraft = NodeMeta.selectCategory(draft, NodeCategory.BIRTHDAY, today)
        assertEquals("生日", birthdayDraft.title)
        assertEquals(NodeKind.COUNTDOWN, birthdayDraft.kind)
        assertEquals(RepeatRule.YEARLY, birthdayDraft.repeat)

        val travelDraft = NodeMeta.selectCategory(birthdayDraft, NodeCategory.TRAVEL, today)
        assertEquals("旅行计划", travelDraft.title)
        assertEquals(RepeatRule.NONE, travelDraft.repeat)
        assertEquals(NodeKind.COUNTDOWN, travelDraft.kind)

        // 入职日默认正计时；原日期在未来时开始日回落到今天
        val joinDraft = NodeMeta.selectCategory(travelDraft, NodeCategory.JOIN, today)
        assertEquals("入职日", joinDraft.title)
        assertEquals(NodeKind.COUNT_UP, joinDraft.kind)
        assertEquals(today, joinDraft.date)

        // 切回自定义：清空自动模板，方向自由切换
        val customDraft = NodeMeta.selectCategory(joinDraft, NodeCategory.CUSTOM, today)
        assertEquals("", customDraft.title)
        assertEquals(RepeatRule.NONE, customDraft.repeat)
    }

    @Test
    fun selectCategory_keepsManualTitle() {
        val manual = NodeDraft(title = "给妈妈过生日", date = today, category = NodeCategory.CUSTOM)
        val birthdayDraft = NodeMeta.selectCategory(manual, NodeCategory.BIRTHDAY, today)
        assertEquals("给妈妈过生日", birthdayDraft.title)
        // 切到别的类型也不会覆盖手动改过的名称
        val examDraft = NodeMeta.selectCategory(birthdayDraft, NodeCategory.EXAM, today)
        assertEquals("给妈妈过生日", examDraft.title)
    }

    @Test
    fun birthdayPerson_updatesAutoTitleOnly() {
        val auto = NodeDraft(title = "生日", date = today, category = NodeCategory.BIRTHDAY)
        val named = NodeMeta.updateBirthdayPerson(auto, "妈妈")
        assertEquals("妈妈的生日", named.title)
        // 再次改名时标题仍跟随
        assertEquals("外婆的生日", NodeMeta.updateBirthdayPerson(named, "外婆").title)
        // 清空姓名回到「生日」
        assertEquals("生日", NodeMeta.updateBirthdayPerson(named, "").title)

        // 手动改过标题后不再覆盖
        val manual = named.copy(title = "妈妈的六十大寿")
        assertEquals("妈妈的六十大寿", NodeMeta.updateBirthdayPerson(manual, "母亲").title)
    }

    // ——— 标签 ———

    @Test
    fun tags_sanitizeAndToggleRespectLimits() {
        assertEquals(
            listOf("家人", "好友"),
            NodeTags.sanitize(listOf(" 家人 ", "好友", "家人", "", "   ")),
        )
        // 单个超过 8 字截断，最多 5 个
        assertEquals("一二三四五六七八", NodeTags.sanitize(listOf("一二三四五六七八九十")).first())
        val many = NodeTags.sanitize(listOf("a", "b", "c", "d", "e", "f", "g"))
        assertEquals(5, many.size)
        assertEquals(listOf("a", "b", "c", "d", "e"), many)
        assertEquals(emptyList<String>(), NodeTags.sanitize(null))

        val toggled = NodeTags.toggle(listOf("家人"), "好友")
        assertEquals(listOf("家人", "好友"), toggled)
        assertEquals(listOf("家人"), NodeTags.toggle(toggled, "好友"))
        // 已满 5 个时不再加入新标签
        val full = listOf("1", "2", "3", "4", "5")
        assertEquals(full, NodeTags.toggle(full, "6"))
        // 已选中的标签仍可取消
        assertEquals(listOf("2", "3", "4", "5"), NodeTags.toggle(full, "1"))
        // 超过 8 字的输入被截断后再匹配
        assertEquals(listOf("一二三四五六七八"), NodeTags.toggle(emptyList(), "一二三四五六七八九十"))
    }

    @Test
    fun tags_usedTagsFollowPresetOrderThenCustom() {
        val nodes = listOf(
            TimeNode(id = "1", title = "a", kind = NodeKind.COUNTDOWN, anchorDate = "2026-12-27", tags = listOf("学习", "自创B")),
            TimeNode(id = "2", title = "b", kind = NodeKind.COUNTDOWN, anchorDate = "2026-12-28", tags = listOf("家人", "自创A", "学习")),
        )
        assertEquals(listOf("家人", "学习", "自创B", "自创A"), NodeTags.usedTags(nodes))
        val candidates = NodeTags.candidates(listOf("自创A"), listOf("自创B"))
        assertTrue(candidates.containsAll(NodeTags.PRESETS))
        assertTrue(candidates.indexOf("自创A") < candidates.indexOf("自创B"))
    }

    @Test
    fun search_matchesTags() {
        val node = TimeNode(
            id = "a",
            title = "冰岛极光之旅",
            kind = NodeKind.COUNTDOWN,
            anchorDate = "2026-12-27",
            tags = listOf("旅行", "好友"),
        )
        assertTrue(NodeOrdering.matches(node, "好友"))
        assertTrue(NodeOrdering.matches(node, "旅行"))
        assertFalse(NodeOrdering.matches(node, "家人"))
        assertEquals(listOf(node), NodeOrdering.search(listOf(node), "好友"))
    }

    // ——— 生日与「本月生日」 ———

    @Test
    fun birthdaysInMonth_collectsSolarAndLunarBirthdays() {
        val mom = birthday(
            id = "mom",
            title = "妈妈的生日",
            anchor = "2026-12-27",
            calendar = CalendarMode.LUNAR,
            lunarMonth = 11,
            lunarDay = 19,
            person = "妈妈",
            birthYear = 1968,
        )
        val solar = birthday(id = "solar", title = "小林的生日", anchor = "2026-12-20", person = "小林", birthYear = 2000)
        val passed = birthday(id = "passed", title = "已过的生日", anchor = "2026-12-01", repeat = RepeatRule.NONE)
        val otherMonth = birthday(id = "other", title = "别的月份", anchor = "2026-06-01")
        val archived = birthday(id = "archived", title = "归档生日", anchor = "2026-12-10", archived = true)
        val notBirthday = TimeNode(
            id = "custom",
            title = "不是生日",
            kind = NodeKind.COUNTDOWN,
            anchorDate = "2026-12-18",
            category = NodeCategory.TRAVEL,
        )

        val list = NodeMeta.birthdaysInMonth(listOf(mom, solar, passed, otherMonth, archived, notBirthday), today)
        assertEquals(listOf("passed", "solar", "mom"), list.map { it.node.id })
        assertEquals("小林", list[1].displayName)
        assertEquals(LocalDate.of(2026, 12, 20), list[1].date)
        assertEquals(5L, list[1].days)
        assertEquals(26, list[1].age)
        assertEquals(-14L, list[0].days)
        assertEquals(12L, list[2].days)
        // 农历冬月十九 → 公历 2026-12-27；即使关闭年重复也照常汇总
        assertEquals(LocalDate.of(2026, 12, 27), list[2].date)
        assertEquals(58, list[2].age)
        assertEquals("妈妈", list[2].displayName)
        assertTrue(list.none { it.node.id == "archived" || it.node.id == "other" || it.node.id == "custom" })

        // 关闭年重复的生日仍汇总（passed 的 repeat 为 NONE）
        assertEquals(RepeatRule.NONE, passed.repeat)
    }

    @Test
    fun birthdaysInMonth_hidesWhenNoBirthdayInMonth() {
        val otherMonth = birthday(id = "other", title = "别的月份", anchor = "2026-06-01")
        assertTrue(NodeMeta.birthdaysInMonth(listOf(otherMonth), today).isEmpty())
    }

    @Test
    fun birthdayCountdownLabel_wording() {
        assertEquals("还有 5 天", NodeMeta.birthdayCountdownLabel(5))
        assertEquals("就是今天", NodeMeta.birthdayCountdownLabel(0))
        assertEquals("已过 3 天", NodeMeta.birthdayCountdownLabel(-3))
    }

    @Test
    fun nextBirthday_rollsToNextYearAndComputesAge() {
        val node = birthday(id = "s", title = "生日", anchor = "2026-12-10", birthYear = 1990)
        // 今年生日已过 → 下一次在明年
        assertEquals(LocalDate.of(2027, 12, 10), NodeMeta.nextBirthday(node, today))
        assertEquals(37, NodeMeta.ageOnNextBirthday(node, today))
        // 今年生日还没到
        val upcoming = birthday(id = "u", title = "生日", anchor = "2026-12-20", birthYear = 1990)
        assertEquals(LocalDate.of(2026, 12, 20), NodeMeta.nextBirthday(upcoming, today))
        assertEquals(36, NodeMeta.ageOnNextBirthday(upcoming, today))
        // 未填出生年份时没有岁数
        assertNull(NodeMeta.ageOnNextBirthday(node.copy(birthYear = null), today))
    }

    @Test
    fun sampleData_momIsBirthdayWithMemo() {
        val nodes = SampleData.build(today)
        val mom = nodes.first { it.id == "sample-mom" }
        assertEquals(NodeCategory.BIRTHDAY, mom.category)
        assertEquals(listOf("家人"), mom.tags)
        assertEquals("妈妈", mom.birthdayPerson)
        assertEquals(1968, mom.birthYear)
        val list = NodeMeta.birthdaysInMonth(nodes, today)
        assertEquals(listOf("sample-mom"), list.map { it.node.id })
        assertEquals(12L, list.first().days)
        assertEquals(58, list.first().age)
        assertEquals(NodeCategory.TRAVEL, nodes.first { it.id == "sample-aurora" }.category)
        assertEquals(NodeCategory.ANNIVERSARY, nodes.first { it.id == "sample-together" }.category)
        assertEquals(NodeCategory.EXAM, nodes.first { it.id == "sample-exam" }.category)
    }

    // ——— 备份、导出与持久化 ———

    @Test
    fun backup_keepsCategoryTagsAndBirthdayFields() {
        val json = """
            {"version":1,"exportedAt":123,"nodes":[
              {"id":"a","title":"妈妈的生日","kind":"COUNTDOWN","anchorDate":"2026-12-27",
               "category":"BIRTHDAY","tags":["家人"," 妈妈 ","家人"],
               "birthdayPerson":"妈妈","birthdayLikes":"康乃馨","birthdayAvoid":"海鲜过敏","birthYear":1968}
            ]}
        """.trimIndent()
        val node = BackupManager.parsePayload(json).nodes.first()
        assertEquals(NodeCategory.BIRTHDAY, node.category)
        assertEquals(listOf("家人", "妈妈"), node.tags)
        assertEquals("妈妈", node.birthdayPerson)
        assertEquals("康乃馨", node.birthdayLikes)
        assertEquals("海鲜过敏", node.birthdayAvoid)
        assertEquals(1968, node.birthYear)

        // 旧备份缺少新字段时回落到自定义类型与空标签
        val old = BackupManager.parsePayload(
            """{"version":1,"nodes":[{"id":"b","title":"旧节点","kind":"COUNTDOWN","anchorDate":"2026-12-27"}]}""",
        ).nodes.first()
        assertEquals(NodeCategory.CUSTOM, old.category)
        assertTrue(old.tags.isEmpty())
        assertNull(old.birthdayPerson)
        assertNull(old.birthYear)
    }

    @Test
    fun gson_roundTripPreservesNewFields() {
        val node = TimeNode(
            id = "a",
            title = "入职纪念",
            kind = NodeKind.COUNT_UP,
            anchorDate = "2025-07-01",
            category = NodeCategory.JOIN,
            tags = listOf("工作"),
        )
        val restored = Gson().fromJson(Gson().toJson(node), TimeNode::class.java)
        assertEquals(NodeCategory.JOIN, restored.category)
        assertEquals(listOf("工作"), restored.tags)
        assertEquals(NodeKind.COUNT_UP, restored.kind)
    }

    @Test
    fun markdownExport_addsCategoryTagsAndBirthdayMemo() {
        val node = birthday(
            id = "a",
            title = "妈妈的生日",
            anchor = "2026-12-27",
            calendar = CalendarMode.LUNAR,
            lunarMonth = 11,
            lunarDay = 19,
            person = "妈妈",
            birthYear = 1968,
        ).copy(
            tags = listOf("家人"),
            birthdayLikes = "康乃馨",
            birthdayAvoid = "海鲜过敏",
        )
        val md = BackupManager.exportMarkdown(listOf(node), today, zone)
        assertTrue(md.contains("- 类型：生日"))
        assertTrue(md.contains("- 标签：家人"))
        assertTrue(md.contains("- 计时：倒数日"))
        assertTrue(md.contains("- 生日备忘：姓名：妈妈 · 喜好：康乃馨 · 忌口与过敏：海鲜过敏 · 出生年份：1968"))

        // 自定义且无标签的节点不输出标签行
        val custom = TimeNode(id = "c", title = "普通", kind = NodeKind.COUNTDOWN, anchorDate = "2026-12-27")
        val customMd = BackupManager.exportMarkdown(listOf(custom), today, zone)
        assertTrue(customMd.contains("- 类型：自定义"))
        assertFalse(customMd.contains("- 标签："))
        assertFalse(customMd.contains("- 生日备忘："))
    }

    @Test
    fun draftWithDate_keepsLunarFieldsInSync() {
        val lunar = NodeDraft(date = today, calendar = CalendarMode.LUNAR).withDate(LocalDate.of(2026, 12, 27))
        assertEquals(LocalDate.of(2026, 12, 27), lunar.date)
        assertEquals(11, lunar.lunarMonth)
        assertEquals(19, lunar.lunarDay)
        // 生日类型的模板标题
        assertEquals("外婆的生日", NodeMeta.templateTitle(NodeCategory.BIRTHDAY, "外婆"))
        assertEquals("我们的纪念日", NodeMeta.templateTitle(NodeCategory.ANNIVERSARY))
        assertEquals("", NodeMeta.templateTitle(NodeCategory.CUSTOM))
    }
}
