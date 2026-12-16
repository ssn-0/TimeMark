package com.ssn.timemark.ui.river

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ssn.timemark.data.NodeKind
import com.ssn.timemark.data.RepeatRule
import com.ssn.timemark.data.TimeMath
import com.ssn.timemark.data.TimeNode
import com.ssn.timemark.ui.components.PhotoImage
import com.ssn.timemark.ui.components.quietClickable
import com.ssn.timemark.ui.components.shadowSoft
import com.ssn.timemark.ui.theme.ApricotDeep
import com.ssn.timemark.ui.theme.ApricotSoft
import com.ssn.timemark.ui.theme.CardWhite
import com.ssn.timemark.ui.theme.Ink
import com.ssn.timemark.ui.theme.InkSecondary
import com.ssn.timemark.ui.theme.InkTertiary
import com.ssn.timemark.ui.theme.PaperBg
import java.time.LocalDate

/** 长河筛选胶囊 */
enum class RiverFilter(val label: String, val kind: NodeKind?) {
    ALL("全部", null),
    COUNTDOWN("倒数回忆", NodeKind.COUNTDOWN),
    COUNT_UP("正计时", NodeKind.COUNT_UP),
}

private data class RiverEntry(
    val node: TimeNode,
    val timing: TimeMath.Timing,
)

/**
 * 「长河」时间线回顾页：
 * 统计横幅 + 筛选胶囊 + 按年份分组的时间轴与回忆卡片。
 */
@Composable
fun RiverScreen(
    nodes: List<TimeNode>,
    today: LocalDate,
    onOpenNode: (TimeNode) -> Unit,
    onGeneratePoster: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var filter by rememberSaveable { mutableStateOf(RiverFilter.ALL) }
    val totalNodes = nodes.size
    val totalNotes = nodes.sumOf { it.notes.size }

    val entries = remember(nodes, today, filter) {
        nodes
            .filter { node -> filter.kind == null || node.kind == filter.kind }
            .map { node -> RiverEntry(node, TimeMath.timing(node, today)) }
            .sortedWith(
                compareByDescending<RiverEntry> { it.timing.date }
                    .thenByDescending { it.node.createdAt },
            )
    }
    val grouped = remember(entries) {
        entries.groupBy { it.timing.date.year }
            .toSortedMap(compareByDescending { it })
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(PaperBg)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 132.dp),
    ) {
        item(key = "header") {
            RiverHeader(onGeneratePoster = onGeneratePoster)
        }
        item(key = "stats") {
            Spacer(Modifier.height(12.dp))
            RiverStatsBanner(nodeCount = totalNodes, noteCount = totalNotes)
            Spacer(Modifier.height(18.dp))
        }
        item(key = "filters") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RiverFilter.entries.forEach { item ->
                    RiverFilterPill(
                        label = item.label,
                        selected = item == filter,
                        onClick = { filter = item },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        if (entries.isEmpty()) {
            item(key = "empty") {
                RiverEmptyState(filter = filter)
            }
        } else {
            grouped.forEach { (year, yearEntries) ->
                item(key = "year-$year") {
                    Text(
                        text = "$year",
                        fontFamily = FontFamily.Serif,
                        fontSize = 31.sp,
                        lineHeight = 38.sp,
                        fontWeight = FontWeight.Light,
                        color = Color(0xFFB3A698),
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.padding(start = 2.dp, top = 16.dp, bottom = 10.dp),
                    )
                }
                itemsIndexed(
                    items = yearEntries,
                    key = { _, entry -> entry.node.id },
                ) { index, entry ->
                    RiverTimelineRow(
                        entry = entry,
                        isFirst = index == 0,
                        isLast = index == yearEntries.lastIndex,
                        onClick = { onOpenNode(entry.node) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RiverHeader(onGeneratePoster: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "长河",
            fontSize = 25.sp,
            fontWeight = FontWeight.SemiBold,
            color = Ink,
            letterSpacing = 0.4.sp,
            modifier = Modifier.weight(1f),
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .quietClickable(onClick = onGeneratePoster)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Share,
                contentDescription = null,
                tint = Color(0xFFA58B78),
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = "生成长图",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFFA58B78),
            )
        }
    }
}

@Composable
private fun RiverStatsBanner(nodeCount: Int, noteCount: Int) {
    val numberStyle = SpanStyle(
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
        color = Color(0xFFB77F5F),
        fontFeatureSettings = "tnum",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadowSoft(8.dp, RoundedCornerShape(20.dp), Color(0x14B08A6A))
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFFF9EEE3), Color(0xFFF7E9DC), Color(0xFFFAF2EA)),
                ),
            )
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Text(
            text = buildAnnotatedString {
                append("你已在这里安放了 ")
                withStyle(numberStyle) { append("$nodeCount") }
                append(" 个重要日子，\n写下 ")
                withStyle(numberStyle) { append("$noteCount") }
                append(" 篇随笔。")
            },
            fontSize = 15.sp,
            lineHeight = 27.sp,
            color = Ink,
        )
    }
}

@Composable
private fun RiverFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(shape)
            .background(if (selected) ApricotSoft else CardWhite)
            .border(
                width = 1.dp,
                color = if (selected) Color.Transparent else Color(0xFFEFE9E1),
                shape = shape,
            )
            .quietClickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) Color(0xFF8C624B) else Ink,
            maxLines = 1,
        )
    }
}

@Composable
private fun RiverTimelineRow(
    entry: RiverEntry,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp)
            .height(IntrinsicSize.Min),
    ) {
        // 左侧时间轴：细线 + 圆点
        Box(
            modifier = Modifier
                .width(22.dp)
                .fillMaxHeight(),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val dotY = 23.dp.toPx()
                val startY = if (isFirst) dotY else -2f
                val endY = if (isLast) dotY else size.height + 2f
                drawLine(
                    color = Color(0xFFEFE8DF),
                    start = Offset(cx, startY),
                    end = Offset(cx, endY),
                    strokeWidth = 1.5.dp.toPx(),
                )
                drawCircle(
                    color = Color(0xFFF1E4D9),
                    radius = 8.5.dp.toPx(),
                    center = Offset(cx, dotY),
                )
                drawCircle(
                    color = Color(0xFFB99C88),
                    radius = 3.8.dp.toPx(),
                    center = Offset(cx, dotY),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        RiverCard(
            entry = entry,
            onClick = onClick,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun RiverCard(
    entry: RiverEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val node = entry.node
    val timing = entry.timing
    val date = timing.date
    val dateText = "%02d月%02d日".format(date.monthValue, date.dayOfMonth)
    val status = riverStatus(node, timing)

    val sortedNotes = remember(node.notes) { node.notes.sortedByDescending { it.createdAt } }
    val latestNote = sortedNotes.firstOrNull()
    val photoCount = remember(node.notes) { node.notes.sumOf { it.photos.size } }
    val coverPhoto = remember(node.notes) {
        sortedNotes.firstNotNullOfOrNull { note -> note.photos.firstOrNull() }
    }
    val excerpt = latestNote?.content
        ?.replace('\n', ' ')
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let { text -> if (text.length > 24) "“${text.take(24)}…”" else "“$text”" }
    val stats = remember(node.notes, node.checklist, photoCount) {
        buildList {
            if (node.notes.isNotEmpty()) add("共 ${node.notes.size} 篇随笔")
            if (photoCount > 0) add("$photoCount 张照片")
            if (node.notes.isEmpty() && node.checklist.isNotEmpty()) {
                add("准备清单 ${node.checklistDone}/${node.checklist.size}")
            }
        }.joinToString(" · ")
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadowSoft(6.dp, RoundedCornerShape(20.dp), Color(0x146B5B4A))
            .clip(RoundedCornerShape(20.dp))
            .background(CardWhite)
            .quietClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = dateText,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
            )
            Text(
                text = " · ",
                fontSize = 15.sp,
                color = InkTertiary,
            )
            Text(
                text = node.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = status,
            fontSize = 12.sp,
            color = InkSecondary,
        )
        Spacer(Modifier.height(10.dp))

        when {
            excerpt != null && coverPhoto != null -> {
                Row(verticalAlignment = Alignment.Top) {
                    PhotoImage(
                        path = coverPhoto,
                        modifier = Modifier
                            .size(60.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentDescription = "回忆照片",
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = excerpt,
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp,
                            color = Ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (stats.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stats,
                                fontSize = 11.5.sp,
                                color = InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            excerpt != null -> {
                Text(
                    text = excerpt,
                    fontSize = 13.5.sp,
                    lineHeight = 21.sp,
                    color = Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (stats.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stats,
                        fontSize = 11.5.sp,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            else -> {
                Text(
                    text = "还没有留下随笔，点开记一笔。",
                    fontSize = 12.5.sp,
                    color = InkTertiary,
                )
                if (stats.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stats,
                        fontSize = 11.5.sp,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun riverStatus(node: TimeNode, timing: TimeMath.Timing): String {
    return if (node.kind == NodeKind.COUNTDOWN) {
        when {
            node.archived -> "已结束"
            timing.days < 0 -> "已结束 · 已过去 ${-timing.days} 天"
            timing.days == 0L -> "就是今天"
            node.repeat != RepeatRule.NONE -> "${node.repeat.suffix} · 还有 ${timing.days} 天"
            else -> "倒数中 · 还有 ${timing.days} 天"
        }
    } else {
        if (timing.days >= 0) {
            "正计时 · 已过 ${timing.days} 天"
        } else {
            "正计时 · 还有 ${-timing.days} 天开始"
        }
    }
}

@Composable
private fun RiverEmptyState(filter: RiverFilter) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 46.dp, bottom = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(ApricotSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Inventory2,
                contentDescription = null,
                tint = Color(0xFFD2A084),
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = if (filter == RiverFilter.ALL) "长河还很安静" else "这一段长河还没有故事",
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = Ink,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (filter == RiverFilter.ALL) {
                "去「当下」安放一个重要日子，\n这里会按年份珍藏你走过的每一步。"
            } else {
                "换一个筛选看看，或回到「当下」新建一个节点。"
            },
            fontSize = 12.sp,
            lineHeight = 19.sp,
            color = InkSecondary,
            textAlign = TextAlign.Center,
        )
    }
}
