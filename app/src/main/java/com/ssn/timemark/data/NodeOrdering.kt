package com.ssn.timemark.data

import java.time.LocalDate
import kotlin.math.abs

/**
 * 首页「近期节点」的排序与搜索逻辑（纯函数，便于单元测试）。
 */
object NodeOrdering {

    /**
     * 近期节点排序规则（置顶节点单独作为 Hero 主卡，不参与这里排序）：
     * 1. 先按「离今天多近」排序（天数绝对值升序）——即将到来的、刚刚过去的、正在进行中的排在前；
     * 2. 同样近时，倒数日排在正计时之前；
     * 3. 仍相同则新建的排在前面。
     */
    fun orderRecent(nodes: List<TimeNode>, today: LocalDate): List<TimeNode> =
        nodes.sortedWith(
            compareBy<TimeNode> { distance(node = it, today = today) }
                .thenBy { if (it.kind == NodeKind.COUNTDOWN) 0 else 1 }
                .thenByDescending { it.createdAt },
        )

    private fun distance(node: TimeNode, today: LocalDate): Long =
        abs(TimeMath.timing(node, today).days)

    /** 是否命中搜索关键词：匹配节点名称、标签、准备清单项与随笔正文（不区分大小写） */
    fun matches(node: TimeNode, query: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        if (node.title.contains(q, ignoreCase = true)) return true
        if (node.tags.any { it.contains(q, ignoreCase = true) }) return true
        if (node.checklist.any { it.text.contains(q, ignoreCase = true) }) return true
        if (node.notes.any { it.content.contains(q, ignoreCase = true) }) return true
        return false
    }

    /** 按关键词过滤节点；空关键词返回全部 */
    fun search(nodes: List<TimeNode>, query: String): List<TimeNode> {
        val q = query.trim()
        if (q.isEmpty()) return nodes
        return nodes.filter { matches(it, q) }
    }
}
