package com.ssn.timemark.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 计算每个节点下一次「温和提醒」的触发时刻（纯逻辑，便于单元测试）。
 */
object ReminderPlanner {

    /** 一条待调度的提醒 */
    data class Plan(
        val nodeId: String,
        val title: String,
        val message: String,
        val triggerAtMillis: Long,
    )

    /**
     * 计算节点在 [now] 之后的下一次提醒；不提醒、已归档或已无后续提醒时返回 null。
     *
     * - 倒数日：目标日（重复节点取下一次）提前 [ReminderPreset.advanceDays] 天的 09:00；
     *   若这个时刻已经过去，重复节点顺延到下一次循环，不重复节点则不再提醒。
     * - 正计时：开始日提前 advanceDays 天的 09:00；开始时间已过则不再提醒。
     *
     * 文案按「送达当天」的剩余天数来写（提前 N 天提醒，送达时正好还有 N 天），
     * 避免提前生成的通知文案在真正送达时已经过期。
     */
    fun nextPlan(
        node: TimeNode,
        now: LocalDateTime,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Plan? {
        val preset = node.reminder
        if (preset == ReminderPreset.NONE || node.archived) return null

        val today = now.toLocalDate()
        val nowMillis = now.atZone(zone).toInstant().toEpochMilli()
        val advance = preset.advanceDays.toLong()

        fun triggerAt(baseDate: LocalDate): Long =
            baseDate.minusDays(advance)
                .atTime(preset.hour, preset.minute)
                .atZone(zone).toInstant().toEpochMilli()

        return if (node.kind == NodeKind.COUNTDOWN) {
            var occurrence = TimeMath.effectiveDate(node, today)
            var trigger = triggerAt(occurrence)
            if (trigger <= nowMillis) {
                if (node.repeat == RepeatRule.NONE) return null
                // 跳过已经错过提醒的这一轮，顺延到下一次循环
                occurrence = TimeMath.effectiveDate(node, today.plusDays(advance + 1L))
                trigger = triggerAt(occurrence)
                if (trigger <= nowMillis) return null
            }
            val message = if (preset.advanceDays <= 0) {
                "今天就是「${node.title}」，愿这一天温柔又难忘。"
            } else {
                "还有 ${preset.advanceDays} 天就是「${node.title}」了，慢慢准备，不必着急。"
            }
            Plan(nodeId = node.id, title = "时光节点", message = message, triggerAtMillis = trigger)
        } else {
            val start = TimeMath.parseDate(node.anchorDate)
            val trigger = triggerAt(start)
            if (trigger <= nowMillis) return null
            val message = if (preset.advanceDays <= 0) {
                "「${node.title}」从今天开始，愿接下来的日子值得记下。"
            } else {
                "距离「${node.title}」开始还有 ${preset.advanceDays} 天。"
            }
            Plan(nodeId = node.id, title = "时光节点", message = message, triggerAtMillis = trigger)
        }
    }

    /** 为所有节点生成当前应该调度的提醒列表 */
    fun plans(
        nodes: List<TimeNode>,
        now: LocalDateTime,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<Plan> = nodes.mapNotNull { nextPlan(it, now, zone) }
}
