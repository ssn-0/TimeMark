package com.ssn.timemark.data

import java.time.LocalDate
import java.time.ZoneId

/**
 * 首次启动（或恢复示例数据）时写入的示例节点。
 * 日期按安装当天动态推算，保证首页上的「还有 12 天 / 已过 412 天」等演示状态始终成立。
 */
object SampleData {

    /** 示例照片通过 preset 前缀映射到 drawable 资源，和封面图的处理方式保持一致 */
    const val PHOTO_PRESET_AURORA = "preset:aurora"
    const val PHOTO_PRESET_NOTEBOOK = "preset:notebook"
    const val PHOTO_PRESET_SUNSET = "preset:sunset"

    private val togetherNotes = listOf(
        "下班路上买了两支栀子花，插在玻璃瓶里香了一整晚。",
        "第一次一起做晚饭，厨房有点乱，但味道意外地好。",
        "周末去河边散步，风很轻，我们聊了很多以后的事。",
        "下雨天窝在沙发上看完了整部电影，片尾曲循环了很久。",
        "今天一起去了常去的咖啡馆，靠窗的位置刚好空着。",
        "拍了一张很好看的合照，设成了新的聊天背景。",
        "你把最后一块蛋糕留给了我，说要记住这个味道。",
        "一起逛了旧书店，带回来一本有点旧的诗集。",
        "傍晚的云特别好看，我们站在天桥上看了很久。",
        "第一次一起坐末班车回家，车厢里只剩我们两个人。",
        "学会了你常做的那道番茄牛腩，下次换我做给你吃。",
        "冬天很冷，但你口袋里的温度刚刚好。",
        "在阳台上种的小薄荷冒出了新芽，我们给它取了名字。",
        "一起去了海边，风把头发吹得乱七八糟，笑得很开心。",
        "深夜聊到很晚，说起以后想住在一个有小院子的地方。",
        "纪念日没有去很远的地方，只是一起吃了一碗热汤面。",
        "整理相册时才发现，我们已经一起走过了这么多地方。",
        "今天也在认真生活，并且很庆幸身边的人是你。",
    )

    fun build(today: LocalDate): List<TimeNode> {
        val zone = ZoneId.systemDefault()
        val dayMs = 24L * 60 * 60 * 1000

        // 1. 置顶主卡：冰岛极光之旅（距目标日 12 天，清单 4/6，随笔 2 篇）
        val auroraTarget = today.plusDays(12)
        val aurora = TimeNode(
            id = "sample-aurora",
            title = "冰岛极光之旅",
            kind = NodeKind.COUNTDOWN,
            anchorDate = TimeMath.formatIso(auroraTarget),
            calendar = CalendarMode.SOLAR,
            repeat = RepeatRule.NONE,
            reminder = ReminderPreset.ONE_DAY,
            mood = MoodTone.MIST,
            pinned = true,
            coverPreset = "aurora",
            checklist = listOf(
                ChecklistItem("aurora-c1", "办理申根签证与保险", true),
                ChecklistItem("aurora-c2", "预订雷克雅未克首晚住宿", true),
                ChecklistItem("aurora-c3", "兑换少量冰岛克朗现金", false),
                ChecklistItem("aurora-c4", "整理防风防水羽绒服", false),
                ChecklistItem("aurora-c5", "确认极光观测团行程", true),
                ChecklistItem("aurora-c6", "下载离线地图与离线翻译", true),
            ),
            notes = listOf(
                TimeNote(
                    id = "aurora-n1",
                    content = "终于把极光团的行程确认单打印出来了！带上厚外套，期待看到漫天绿光。",
                    // 今天 15:40 写下，距离出发还有 12 天
                    createdAt = today.atTime(15, 40).atZone(zone).toInstant().toEpochMilli(),
                    photos = listOf(PHOTO_PRESET_AURORA, PHOTO_PRESET_NOTEBOOK),
                ),
                TimeNote(
                    id = "aurora-n2",
                    content = "抢到了特价机票，开始认真做行程攻略。",
                    // 出发前 30 天（例如 11 月 27 日）写下
                    createdAt = auroraTarget.minusDays(30).atTime(19, 20).atZone(zone).toInstant().toEpochMilli(),
                ),
            ),
            archived = false,
            category = NodeCategory.TRAVEL,
            tags = listOf("旅行"),
            // 提前 30 天就创建了这个节点（出发前 30 天）
            createdAt = auroraTarget.minusDays(30).atTime(20, 15).atZone(zone).toInstant().toEpochMilli(),
        )

        // 2. 妈妈的生日：农历每年重复，下一次为下一个农历冬月十九
        val momNext = LunarCalendar.nextOccurrence(11, 19, today) ?: today.plusDays(28)
        val mom = TimeNode(
            id = "sample-mom",
            title = "妈妈的生日",
            kind = NodeKind.COUNTDOWN,
            anchorDate = TimeMath.formatIso(momNext),
            calendar = CalendarMode.LUNAR,
            lunarMonth = 11,
            lunarDay = 19,
            repeat = RepeatRule.YEARLY,
            reminder = ReminderPreset.ONE_DAY,
            mood = MoodTone.APRICOT,
            checklist = listOf(
                ChecklistItem("mom-c1", "订一束康乃馨", true),
                ChecklistItem("mom-c2", "亲手写一张贺卡", false),
            ),
            notes = emptyList(),
            archived = false,
            category = NodeCategory.BIRTHDAY,
            tags = listOf("家人"),
            birthdayPerson = "妈妈",
            birthdayLikes = "康乃馨、桂花糕",
            birthdayAvoid = "海鲜过敏",
            birthYear = 1968,
            // 提前 6 天创建
            createdAt = today.minusDays(6).atTime(21, 0).atZone(zone).toInstant().toEpochMilli(),
        )

        // 3. 在一起：正计时，已过 412 天，随笔 18 篇
        val togetherStart = today.minusDays(412)
        val startMillis = togetherStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val togetherNoteList = togetherNotes.mapIndexed { index, text ->
            TimeNote(
                id = "together-n${index + 1}",
                content = text,
                createdAt = startMillis + (6 + index * 22L) * dayMs + 20 * 3600_000L + 30 * 60_000L,
            )
        }
        val together = TimeNode(
            id = "sample-together",
            title = "在一起",
            kind = NodeKind.COUNT_UP,
            anchorDate = TimeMath.formatIso(togetherStart),
            calendar = CalendarMode.SOLAR,
            repeat = RepeatRule.NONE,
            reminder = ReminderPreset.SAME_DAY,
            mood = MoodTone.MIST,
            notes = togetherNoteList,
            archived = false,
            category = NodeCategory.ANNIVERSARY,
            tags = listOf("恋人"),
            // 在开始那一天创建，记录这段日子的第 1 天
            createdAt = togetherStart.atTime(9, 0).atZone(zone).toInstant().toEpochMilli(),
        )

        // 4. 考研初试：2027 年 2 月 18 日，清单 2/5
        val exam = TimeNode(
            id = "sample-exam",
            title = "考研初试",
            kind = NodeKind.COUNTDOWN,
            anchorDate = "2027-02-18",
            calendar = CalendarMode.SOLAR,
            repeat = RepeatRule.NONE,
            reminder = ReminderPreset.THREE_DAYS,
            mood = MoodTone.SAGE,
            checklist = listOf(
                ChecklistItem("exam-c1", "确定报考院校与专业", true),
                ChecklistItem("exam-c2", "第一轮真题模拟", true),
                ChecklistItem("exam-c3", "英语作文模板背诵", false),
                ChecklistItem("exam-c4", "政治押题卷刷完", false),
                ChecklistItem("exam-c5", "整理错题本", false),
            ),
            notes = emptyList(),
            archived = false,
            category = NodeCategory.EXAM,
            tags = listOf("学习", "个人"),
            // 提前 20 天创建
            createdAt = today.minusDays(20).atTime(22, 10).atZone(zone).toInstant().toEpochMilli(),
        )

        // 5. 已经结束的回忆：毕业那天（归档节点，只在长河与详情页里出现）
        val gradDay = today.minusDays(178)
        val grad = TimeNode(
            id = "sample-graduation",
            title = "毕业那天",
            kind = NodeKind.COUNTDOWN,
            anchorDate = TimeMath.formatIso(gradDay),
            calendar = CalendarMode.SOLAR,
            repeat = RepeatRule.NONE,
            reminder = ReminderPreset.NONE,
            mood = MoodTone.CLAY,
            checklist = listOf(
                ChecklistItem("grad-c1", "拍毕业照", true),
                ChecklistItem("grad-c2", "领取毕业证书", true),
                ChecklistItem("grad-c3", "和室友吃一顿散伙饭", true),
            ),
            notes = listOf(
                TimeNote(
                    id = "grad-n2",
                    content = "收拾好宿舍，把四年的书装进了两个纸箱，才发现时间过得这么快。",
                    createdAt = gradDay.minusDays(7).atTime(21, 10).atZone(zone).toInstant().toEpochMilli(),
                ),
                TimeNote(
                    id = "grad-n1",
                    content = "最后一门考完，大家在教学楼前拍了合照，谁都没舍得先走。",
                    createdAt = gradDay.atTime(17, 30).atZone(zone).toInstant().toEpochMilli(),
                    photos = listOf(PHOTO_PRESET_SUNSET),
                ),
            ),
            archived = true,
            tags = listOf("个人"),
            completedAt = gradDay.atTime(23, 0).atZone(zone).toInstant().toEpochMilli(),
            // 毕业前 60 天就建好了这个倒数日
            createdAt = gradDay.minusDays(60).atTime(10, 30).atZone(zone).toInstant().toEpochMilli(),
        )

        return listOf(aurora, mom, together, exam, grad)
    }
}
