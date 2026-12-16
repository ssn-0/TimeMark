package com.ssn.timemark.ui.detail

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ssn.timemark.data.CalendarMode
import com.ssn.timemark.data.ChecklistItem
import com.ssn.timemark.data.LunarCalendar
import com.ssn.timemark.data.NodeKind
import com.ssn.timemark.data.NodeMeta
import com.ssn.timemark.data.NoteOrdering
import com.ssn.timemark.data.RepeatRule
import com.ssn.timemark.data.TimeMath
import com.ssn.timemark.data.TimeNode
import com.ssn.timemark.data.TimeNote
import com.ssn.timemark.ui.components.CategoryBadge
import com.ssn.timemark.ui.components.CoverBackground
import com.ssn.timemark.ui.components.PhotoImage
import com.ssn.timemark.ui.components.quietClickable
import com.ssn.timemark.ui.components.shadowSoft
import com.ssn.timemark.ui.theme.Apricot
import com.ssn.timemark.ui.theme.ApricotDeep
import com.ssn.timemark.ui.theme.ApricotSoft
import com.ssn.timemark.ui.theme.CardWhite
import com.ssn.timemark.ui.theme.Ink
import com.ssn.timemark.ui.theme.InkSecondary
import com.ssn.timemark.ui.theme.InkTertiary
import com.ssn.timemark.ui.theme.NumberInk
import com.ssn.timemark.ui.theme.PaperBg
import com.ssn.timemark.ui.theme.PaperWarm
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/**
 * 节点详情页：
 * 渐隐头图 + 可切换单位的大号天数 + 准备清单卡片 + 时光随笔时间轴 + 底部「生成时光长图」。
 */
@Composable
fun DetailScreen(
    node: TimeNode,
    today: LocalDate,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onTogglePin: () -> Unit,
    onSetArchived: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onToggleChecklist: (String) -> Unit,
    onAddChecklist: (String) -> Unit,
    onUpdateChecklist: (String, String) -> Unit,
    onDeleteChecklist: (String) -> Unit,
    onAddNote: (String, List<String>, Long) -> Unit,
    onUpdateNote: (String, String, List<String>, Long) -> Unit,
    onDeleteNote: (String) -> Unit,
    onSetNotePinned: (String, Boolean) -> Unit,
    onGeneratePoster: () -> Unit,
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val timing = remember(node, today) { TimeMath.timing(node, today) }
    val ended = node.archived || (node.kind == NodeKind.COUNTDOWN && timing.days < 0)
    // 不足 30 天时只在「天 / 周」之间切换；达到 30 天后才加入「个月」
    val units = remember(timing.days) {
        if (abs(timing.days) >= 30) {
            TimeMath.DisplayUnit.entries.toList()
        } else {
            listOf(TimeMath.DisplayUnit.DAYS, TimeMath.DisplayUnit.WEEKS)
        }
    }
    var unitIndex by rememberSaveable(node.id) { mutableIntStateOf(0) }
    val unit = units[unitIndex % units.size]

    // 已结束 / 已归档的节点默认收起准备清单，把位置让给时光随笔
    var checklistExpanded by rememberSaveable(node.id) { mutableStateOf(!ended) }
    LaunchedEffect(ended) {
        if (ended) checklistExpanded = false
    }

    var showMenu by remember { mutableStateOf(false) }
    var showDeleteNode by remember { mutableStateOf(false) }
    var checklistEditor by remember { mutableStateOf<ChecklistEditorState?>(null) }
    var deletingChecklistItem by remember { mutableStateOf<ChecklistItem?>(null) }
    var showAddNote by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<TimeNote?>(null) }
    var deletingNote by remember { mutableStateOf<TimeNote?>(null) }
    var photoViewer by remember { mutableStateOf<PhotoViewerState?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PaperBg),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 108.dp),
        ) {
            item(key = "hero") {
                DetailHero(
                    node = node,
                    timing = timing,
                    unit = unit,
                    onCycleUnit = { unitIndex = (unitIndex + 1) % units.size },
                    onBack = onBack,
                    onMore = { showMenu = true },
                )
            }
            val hasBirthdayMemo = node.isBirthday && (
                !node.birthdayPerson.isNullOrBlank() ||
                    !node.birthdayLikes.isNullOrBlank() ||
                    !node.birthdayAvoid.isNullOrBlank() ||
                    node.birthYear != null
                )
            if (hasBirthdayMemo) {
                item(key = "birthday") {
                    Box(modifier = Modifier.padding(horizontal = 20.dp).padding(top = 14.dp)) {
                        BirthdayMemoCard(node = node, today = today)
                    }
                }
            }
            item(key = "checklist") {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .padding(top = if (hasBirthdayMemo) 14.dp else 0.dp),
                ) {
                    ChecklistCard(
                        node = node,
                        canCollapse = ended && node.checklist.isNotEmpty(),
                        expanded = checklistExpanded,
                        onToggleExpand = { checklistExpanded = !checklistExpanded },
                        onToggleItem = onToggleChecklist,
                        onEditItem = { item -> checklistEditor = ChecklistEditorState(itemId = item.id, initialText = item.text) },
                        onAddItem = { checklistEditor = ChecklistEditorState() },
                    )
                }
            }
            item(key = "notes") {
                Box(modifier = Modifier.padding(horizontal = 20.dp).padding(top = 14.dp)) {
                    NotesCard(
                        node = node,
                        today = today,
                        onAddNote = { showAddNote = true },
                        onTogglePin = { note, pinned ->
                            onSetNotePinned(note.id, pinned)
                            onToast(if (pinned) "已置顶这篇随笔" else "已取消置顶")
                        },
                        onEditNote = { note -> editingNote = note },
                        onDeleteNote = { note -> deletingNote = note },
                        onPreviewPhoto = { note, index ->
                            val noteDate = Instant.ofEpochMilli(note.createdAt)
                                .atZone(ZoneId.systemDefault()).toLocalDate()
                            val rel = TimeMath.relativeToAnchor(node, noteDate)
                            val dateLabel = TimeMath.noteDateLabel(note.createdAt, today)
                            photoViewer = PhotoViewerState(
                                photos = note.photos,
                                index = index,
                                noteContent = note.content,
                                timeLabel = "$rel · $dateLabel",
                                nodeLabel = "「${node.title}」 · $rel",
                            )
                        },
                    )
                }
            }
        }

        // 底部固定操作条：生成时光长图
        BottomPosterBar(
            onClick = onGeneratePoster,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    if (showMenu) {
        DetailMenuDialog(
            node = node,
            canArchive = node.archived || (node.kind == NodeKind.COUNTDOWN && timing.days <= 0),
            onDismiss = { showMenu = false },
            onEdit = onEdit,
            onTogglePin = onTogglePin,
            onSetArchived = onSetArchived,
            onDeleteRequest = { showDeleteNode = true },
        )
    }

    if (showDeleteNode) {
        ConfirmDialog(
            title = "删除「${node.title}」？",
            message = "准备清单、随笔与照片会一并移除；删除后 5 秒内可在底部点「撤销」找回。",
            confirmText = "删除",
            onDismiss = { showDeleteNode = false },
            onConfirm = {
                showDeleteNode = false
                onDelete()
            },
        )
    }

    checklistEditor?.let { editor ->
        ChecklistEditorDialog(
            state = editor,
            onDismiss = { checklistEditor = null },
            onConfirm = { text ->
                if (editor.isEdit && editor.itemId != null) {
                    onUpdateChecklist(editor.itemId, text)
                } else {
                    onAddChecklist(text)
                }
                checklistEditor = null
            },
            onDelete = if (editor.isEdit && editor.itemId != null) {
                {
                    checklistEditor = null
                    deletingChecklistItem = node.checklist.firstOrNull { it.id == editor.itemId }
                }
            } else {
                null
            },
        )
    }

    deletingChecklistItem?.let { item ->
        ConfirmDialog(
            title = "删除这条清单项？",
            message = "「${item.text}」将从准备清单中移除。",
            confirmText = "删除",
            onDismiss = { deletingChecklistItem = null },
            onConfirm = {
                onDeleteChecklist(item.id)
                deletingChecklistItem = null
            },
        )
    }

    if (showAddNote || editingNote != null) {
        val editing = editingNote
        NoteEditorDialog(
            editing = editing,
            onDismiss = {
                showAddNote = false
                editingNote = null
            },
            onSave = { content, photos, createdAt ->
                if (editing != null) {
                    onUpdateNote(editing.id, content, photos, createdAt)
                    onToast("已更新这篇随笔")
                } else {
                    onAddNote(content, photos, createdAt)
                    onToast("已记下这一笔")
                }
                showAddNote = false
                editingNote = null
            },
        )
    }

    deletingNote?.let { note ->
        val photoCount = note.photos.size
        ConfirmDialog(
            title = "删除这篇随笔？",
            message = if (photoCount > 0) {
                "这篇随笔与它的 $photoCount 张照片会一并移除，无法恢复。"
            } else {
                "这篇随笔会从时间轴中移除，无法恢复。"
            },
            confirmText = "删除",
            onDismiss = { deletingNote = null },
            onConfirm = {
                onDeleteNote(note.id)
                deletingNote = null
                onToast("已删除这篇随笔")
            },
        )
    }

    photoViewer?.let { viewer ->
        PhotoViewerDialog(
            photos = viewer.photos,
            initialIndex = viewer.index,
            timeLabel = viewer.timeLabel,
            noteContent = viewer.noteContent,
            nodeLabel = viewer.nodeLabel,
            onDismiss = { photoViewer = null },
        )
    }
}

// ———————————————————————————— 头图区 ————————————————————————————

@Composable
private fun DetailHero(
    node: TimeNode,
    timing: TimeMath.Timing,
    unit: TimeMath.DisplayUnit,
    onCycleUnit: () -> Unit,
    onBack: () -> Unit,
    onMore: () -> Unit,
) {
    val todayOnly = node.kind == NodeKind.COUNTDOWN && timing.days == 0L && !node.archived
    val parts = remember(timing.days, unit) { TimeMath.breakdown(timing.days, unit) }
    val hasMeta = !node.category.isCustom || node.tags.isNotEmpty()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (hasMeta) 352.dp else 316.dp),
    ) {
        CoverBackground(
            path = node.coverPath,
            preset = node.coverPreset,
            modifier = Modifier.matchParentSize(),
        )
        // 暖白渐隐蒙层：顶部保留封面色彩，越往下越融进宣纸底色
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to PaperBg.copy(alpha = 0.10f),
                            0.30f to PaperBg.copy(alpha = 0.14f),
                            0.56f to PaperBg.copy(alpha = 0.46f),
                            0.80f to PaperBg.copy(alpha = 0.88f),
                            1.00f to PaperBg,
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // 顶部操作栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .quietClickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = "返回",
                        tint = Ink,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .quietClickable(onClick = onMore),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "更多操作",
                        tint = Ink,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            Spacer(Modifier.height(36.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = detailHeadline(node, timing),
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                    color = Ink,
                    letterSpacing = 0.3.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(2.dp))

                if (todayOnly) {
                    Text(
                        text = "今天",
                        fontFamily = FontFamily.Serif,
                        fontSize = 56.sp,
                        lineHeight = 72.sp,
                        fontWeight = FontWeight.Light,
                        color = NumberInk,
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .quietClickable(onClick = onCycleUnit)
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        parts.forEachIndexed { index, part ->
                            Text(
                                text = "${part.value}",
                                fontFamily = FontFamily.Serif,
                                fontSize = if (parts.size > 1) 50.sp else 60.sp,
                                lineHeight = 68.sp,
                                fontWeight = FontWeight.Light,
                                color = NumberInk,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                modifier = Modifier.alignByBaseline(),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = part.unit,
                                fontSize = if (parts.size > 1) 17.sp else 19.sp,
                                fontWeight = FontWeight.Normal,
                                color = InkSecondary,
                                modifier = Modifier.alignByBaseline(),
                            )
                            if (index != parts.lastIndex) {
                                Spacer(Modifier.width(12.dp))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = detailSubtitle(node, timing, unit),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = InkSecondary,
                    textAlign = TextAlign.Center,
                )
                if (hasMeta) {
                    Spacer(Modifier.height(7.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!node.category.isCustom) {
                            CategoryBadge(category = node.category, large = true)
                        }
                        node.tags.take(3).forEach { tag ->
                            Box(
                                modifier = Modifier
                                    .height(24.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CardWhite.copy(alpha = 0.72f))
                                    .border(1.dp, Color(0xFFEDE4D8), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "# $tag",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF8A7C6D),
                                    maxLines = 1,
                                )
                            }
                        }
                        if (node.tags.size > 3) {
                            Text(
                                text = "+${node.tags.size - 3}",
                                fontSize = 11.sp,
                                color = InkTertiary,
                            )
                        }
                    }
                }
                if (!todayOnly) {
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = "轻点数字切换时间单位",
                        fontSize = 10.sp,
                        color = InkTertiary.copy(alpha = 0.9f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = TimeMath.createdLabel(node),
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = InkTertiary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private fun detailHeadline(node: TimeNode, timing: TimeMath.Timing): String {
    return if (node.kind == NodeKind.COUNTDOWN) {
        when {
            node.archived -> "${node.title} 已经过去"
            timing.days > 0 -> "距离 ${node.title} 还有"
            timing.days == 0L -> "今天就是 ${node.title}"
            else -> "${node.title} 已经过去"
        }
    } else {
        when {
            timing.days >= 0 -> "记录 ${node.title} 已经"
            else -> "距离 ${node.title} 开始还有"
        }
    }
}

private fun detailSubtitle(node: TimeNode, timing: TimeMath.Timing, unit: TimeMath.DisplayUnit): String {
    val magnitude = abs(timing.days)
    val todayOnly = node.kind == NodeKind.COUNTDOWN && timing.days == 0L && !node.archived
    val altUnit = if (unit == TimeMath.DisplayUnit.DAYS) TimeMath.DisplayUnit.WEEKS else TimeMath.DisplayUnit.DAYS
    val alt = if (todayOnly) "今天" else TimeMath.breakdownText(magnitude, altUnit)

    val datePart = when {
        node.kind == NodeKind.COUNTDOWN && node.calendar == CalendarMode.LUNAR && node.lunarMonth != null && node.lunarDay != null -> {
            val base = LunarCalendar.label(node.lunarMonth, node.lunarDay)
            if (node.repeat != RepeatRule.NONE) "$base · ${node.repeat.suffix}" else base
        }

        node.kind == NodeKind.COUNTDOWN -> {
            val base = TimeMath.formatSolar(timing.date)
            if (node.repeat != RepeatRule.NONE) "$base · ${node.repeat.suffix}" else base
        }

        else -> TimeMath.formatSolar(timing.date) + "起"
    }
    return "$alt · $datePart"
}

// ———————————————————————————— 准备清单 ————————————————————————————

@Composable
private fun ChecklistCard(
    node: TimeNode,
    canCollapse: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onToggleItem: (String) -> Unit,
    onEditItem: (ChecklistItem) -> Unit,
    onAddItem: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadowSoft(8.dp, RoundedCornerShape(22.dp), Color(0x146B5B4A))
            .clip(RoundedCornerShape(22.dp))
            .background(CardWhite)
            .padding(horizontal = 18.dp, vertical = 15.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .then(
                    if (canCollapse) Modifier.quietClickable(onClick = onToggleExpand) else Modifier,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "准备清单",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${node.checklistDone}/${node.checklist.size}",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink.copy(alpha = 0.86f),
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Spacer(Modifier.weight(1f))

            if (!canCollapse || expanded) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .quietClickable(onClick = onAddItem)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = Color(0xFFA58E7C),
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = "添加",
                        fontSize = 14.sp,
                        color = Color(0xFFA58E7C),
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            if (canCollapse) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "收起清单" else "展开清单",
                    tint = InkTertiary,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(if (expanded) 180f else 0f),
                )
            }
        }

        AnimatedVisibility(visible = !canCollapse || expanded) {
            Column(modifier = Modifier.padding(top = 2.dp)) {
                if (node.checklist.isEmpty()) {
                    Text(
                        text = "还没有清单项，点右上角「+ 添加」把要准备的事记下来。",
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp,
                        color = InkSecondary,
                        modifier = Modifier.padding(vertical = 10.dp),
                    )
                } else {
                    node.checklist.forEach { item ->
                        ChecklistRow(
                            item = item,
                            onToggle = { onToggleItem(item.id) },
                            onEdit = { onEditItem(item) },
                        )
                    }
                }
            }
        }

        if (canCollapse && !expanded) {
            Text(
                text = "已结束，准备清单已收起 · 轻点上方标题展开",
                fontSize = 11.5.sp,
                color = InkTertiary,
                modifier = Modifier.padding(bottom = 4.dp, start = 2.dp),
            )
        }
    }
}

@Composable
private fun ChecklistRow(
    item: ChecklistItem,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 42.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .quietClickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (item.done) Color(0xFFAA8E7A) else Color.Transparent)
                    .border(
                        width = 1.4.dp,
                        color = if (item.done) Color(0xFFAA8E7A) else Color(0xFFC9C2B8),
                        shape = RoundedCornerShape(6.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (item.done) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "已完成",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(7.dp))
        Text(
            text = item.text,
            fontSize = 14.5.sp,
            lineHeight = 21.sp,
            color = if (item.done) InkTertiary else Ink,
            textDecoration = if (item.done) TextDecoration.LineThrough else null,
            modifier = Modifier
                .weight(1f)
                .quietClickable(onClick = onEdit)
                .padding(vertical = 9.dp),
        )
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .quietClickable(onClick = onEdit),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = "编辑清单项",
                tint = Color(0xFFDCD5CB),
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

// ———————————————————————————— 时光随笔 ————————————————————————————

/** 全屏照片浏览所需的一条随笔上下文 */
private data class PhotoViewerState(
    val photos: List<String>,
    val index: Int,
    val noteContent: String,
    val timeLabel: String,
    val nodeLabel: String,
)

@Composable
private fun NotesCard(
    node: TimeNode,
    today: LocalDate,
    onAddNote: () -> Unit,
    onTogglePin: (TimeNote, Boolean) -> Unit,
    onEditNote: (TimeNote) -> Unit,
    onDeleteNote: (TimeNote) -> Unit,
    onPreviewPhoto: (TimeNote, Int) -> Unit,
) {
    val groups = remember(node.notes) { NoteOrdering.group(node.notes) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadowSoft(8.dp, RoundedCornerShape(22.dp), Color(0x146B5B4A))
            .clip(RoundedCornerShape(22.dp))
            .background(CardWhite)
            .padding(start = 18.dp, end = 18.dp, top = 15.dp, bottom = 4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "时光随笔",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
            )
            if (node.notes.isNotEmpty()) {
                Text(
                    text = "${node.notes.size} 篇",
                    fontSize = 11.sp,
                    color = InkSecondary,
                    modifier = Modifier.padding(start = 7.dp, top = 3.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .quietClickable(onClick = onAddNote)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = Color(0xFFA58E7C),
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = "记一笔",
                    fontSize = 14.sp,
                    color = Color(0xFFA58E7C),
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        if (groups.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(ApricotSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EditNote,
                        contentDescription = null,
                        tint = Color(0xFFC99C81),
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(text = "还没有随笔", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "点右上角「+ 记一笔」，把此刻的心情与照片留在这里。",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = InkSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            Spacer(Modifier.height(4.dp))
            groups.forEachIndexed { groupIndex, group ->
                NoteMonthHeader(
                    label = group.label,
                    count = group.notes.size,
                    topPadding = if (groupIndex == 0) 8.dp else 14.dp,
                )
                group.notes.forEachIndexed { index, note ->
                    NoteTimelineItem(
                        node = node,
                        note = note,
                        today = today,
                        isFirst = index == 0,
                        isLast = index == group.notes.lastIndex,
                        onTogglePin = { pinned -> onTogglePin(note, pinned) },
                        onEdit = { onEditNote(note) },
                        onDelete = { onDeleteNote(note) },
                        onPreviewPhoto = { photoIndex -> onPreviewPhoto(note, photoIndex) },
                    )
                }
            }
        }
    }
}

/** 月份分隔行：暖杏小圆点 + 「2026 年 12 月」 + 细分隔线 + 「N 篇」 */
@Composable
private fun NoteMonthHeader(label: String, count: Int, topPadding: androidx.compose.ui.unit.Dp) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding, bottom = 10.dp)
            .height(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(Apricot),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
            color = Color(0xFF9E9387),
            maxLines = 1,
        )
        Spacer(Modifier.width(9.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(Color(0xFFEFE9E1)),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = "$count 篇",
            fontSize = 10.5.sp,
            color = InkTertiary,
            maxLines = 1,
        )
    }
}

@Composable
private fun NotePinBadge() {
    Row(
        modifier = Modifier
            .height(22.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(ApricotSoft)
            .border(1.dp, Color(0xFFF1D9C7), RoundedCornerShape(11.dp))
            .padding(start = 6.dp, end = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.PushPin,
            contentDescription = null,
            tint = Color(0xFFB97A55),
            modifier = Modifier.size(11.dp),
        )
        Spacer(Modifier.width(2.dp))
        Text(
            text = "置顶",
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFB97A55),
        )
    }
}

@Composable
private fun NoteTimelineItem(
    node: TimeNode,
    note: TimeNote,
    today: LocalDate,
    isFirst: Boolean,
    isLast: Boolean,
    onTogglePin: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onPreviewPhoto: (Int) -> Unit,
) {
    val noteDate = remember(note.createdAt) {
        Instant.ofEpochMilli(note.createdAt).atZone(ZoneId.systemDefault()).toLocalDate()
    }
    val relative = remember(node.anchorDate, node.kind, node.repeat, node.calendar, node.lunarMonth, node.lunarDay, noteDate) {
        TimeMath.relativeToAnchor(node, noteDate)
    }
    val dateLabel = remember(note.createdAt, today) {
        TimeMath.noteDateLabel(note.createdAt, today)
    }
    var menuOpen by remember(note.id) { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
    ) {
        // 左侧时间轴：细线 + 圆点（按月分组内自成一段）
        Box(
            modifier = Modifier
                .width(16.dp)
                .fillMaxHeight(),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val dotY = 10.dp.toPx()
                val topY = if (isFirst) dotY else -2f
                val bottomY = if (isLast) dotY else size.height + 2f
                drawLine(
                    color = Color(0xFFEFE7DD),
                    start = Offset(cx, topY),
                    end = Offset(cx, bottomY),
                    strokeWidth = 1.4.dp.toPx(),
                )
                drawCircle(
                    color = Color(0xFFF1E3D8),
                    radius = 8.dp.toPx(),
                    center = Offset(cx, dotY),
                )
                drawCircle(
                    color = Color(0xFFBFA28F),
                    radius = 3.5.dp.toPx(),
                    center = Offset(cx, dotY),
                )
            }
        }
        Spacer(Modifier.width(8.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (note.pinned) {
                        NotePinBadge()
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = relative,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Ink,
                        maxLines = 1,
                    )
                    Text(
                        text = " · ",
                        fontSize = 12.sp,
                        color = InkTertiary,
                        maxLines = 1,
                    )
                    Text(
                        text = dateLabel,
                        fontSize = 12.sp,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .quietClickable { menuOpen = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = "随笔菜单",
                            tint = InkTertiary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = CardWhite,
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (note.pinned) "取消置顶" else "置顶", fontSize = 13.sp, color = Ink) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.PushPin,
                                    contentDescription = null,
                                    tint = Color(0xFFA58E7C),
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            onClick = {
                                menuOpen = false
                                onTogglePin(!note.pinned)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("编辑", fontSize = 13.sp, color = Ink) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = null,
                                    tint = Color(0xFFA58E7C),
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            onClick = {
                                menuOpen = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("删除", fontSize = 13.sp, color = Color(0xFFB4695B)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = null,
                                    tint = Color(0xFFB4695B),
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            }
            if (note.content.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                CollapsibleNoteText(text = note.content)
            }
            if (note.photos.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                NotePhotoGrid(photos = note.photos, onPreview = onPreviewPhoto)
            }
        }
    }
}

/** 长文折叠：超过 4 行收起，底部渐隐并出现暖杏色「展开」；展开后变为「收起」 */
@Composable
private fun CollapsibleNoteText(text: String) {
    var expanded by remember(text) { mutableStateOf(false) }
    var hasOverflow by remember(text) { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = text,
                fontSize = 14.sp,
                lineHeight = 22.sp,
                letterSpacing = 0.1.sp,
                color = Ink,
                maxLines = if (expanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Clip,
                onTextLayout = { result ->
                    if (!expanded) hasOverflow = result.hasVisualOverflow
                },
            )
            if (!expanded && hasOverflow) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.52f to Color.Transparent,
                                0.8f to CardWhite.copy(alpha = 0.78f),
                                1f to CardWhite,
                            ),
                        ),
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .background(CardWhite)
                        .height(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .quietClickable { expanded = true }
                        .padding(start = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "展开",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ApricotDeep,
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = ApricotDeep,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
        if (hasOverflow && expanded) {
            Row(
                modifier = Modifier
                    .align(Alignment.End)
                    .clip(RoundedCornerShape(8.dp))
                    .quietClickable { expanded = false }
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "收起",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ApricotDeep,
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    tint = ApricotDeep,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

/** 多图宫格：1 张满宽、2 张并排、3 张一行、4 张 2×2、5–9 张 3 列；超过 9 张最后一格盖「+N」 */
@Composable
private fun NotePhotoGrid(photos: List<String>, onPreview: (Int) -> Unit) {
    val spacing = 6.dp
    if (photos.size == 1) {
        PhotoImage(
            path = photos[0],
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .clip(RoundedCornerShape(14.dp))
                .quietClickable { onPreview(0) },
            contentDescription = "随笔照片 1",
        )
        return
    }
    val columns = NoteOrdering.photoGridColumns(photos.size)
    val shown = photos.take(NoteOrdering.MAX_GRID_PHOTOS)
    val extra = photos.size - shown.size
    val cellHeight = when {
        photos.size == 2 -> 132.dp
        photos.size == 3 -> 102.dp
        photos.size == 4 -> 104.dp
        else -> 88.dp
    }

    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        shown.chunked(columns).forEachIndexed { rowIndex, rowPhotos ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing),
            ) {
                rowPhotos.forEachIndexed { columnIndex, path ->
                    val index = rowIndex * columns + columnIndex
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(cellHeight)
                            .clip(RoundedCornerShape(12.dp))
                            .quietClickable { onPreview(index) },
                    ) {
                        PhotoImage(
                            path = path,
                            modifier = Modifier.fillMaxSize(),
                            contentDescription = "随笔照片 ${index + 1}",
                        )
                        if (extra > 0 && index == shown.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(Color(0x9914110F)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "+$extra",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
                repeat(columns - rowPhotos.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

// ———————————————————————————— 生日备忘 ————————————————————————————

/** 生日专属备忘卡：对方姓名 / 喜好 / 忌口 & 过敏，未填的字段不显示；填了出生年份时右上角显示「将满 N 岁」 */
@Composable
private fun BirthdayMemoCard(node: TimeNode, today: LocalDate) {
    val age = remember(node.birthYear, node.anchorDate, node.calendar, node.lunarMonth, node.lunarDay, today) {
        NodeMeta.ageOnNextBirthday(node, today)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadowSoft(8.dp, RoundedCornerShape(22.dp), Color(0x146B5B4A))
            .clip(RoundedCornerShape(22.dp))
            .background(CardWhite)
            .padding(horizontal = 18.dp, vertical = 15.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "生日备忘",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
            )
            Spacer(Modifier.weight(1f))
            if (age != null) {
                Box(
                    modifier = Modifier
                        .height(26.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(ApricotSoft)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "将满 $age 岁",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = ApricotDeep,
                        maxLines = 1,
                    )
                }
            }
        }
        node.birthdayPerson?.let { BirthdayMemoLine(label = "对方姓名", value = it) }
        node.birthdayLikes?.let { BirthdayMemoLine(label = "喜好", value = it) }
        node.birthdayAvoid?.let { BirthdayMemoLine(label = "忌口 & 过敏", value = it) }
    }
}

@Composable
private fun BirthdayMemoLine(label: String, value: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 11.dp)
            .height(1.dp)
            .background(Color(0xFFF4EEE6)),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            color = InkSecondary,
            modifier = Modifier
                .width(86.dp)
                .padding(top = 2.dp),
        )
        Text(
            text = value,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            color = Ink,
            modifier = Modifier.weight(1f),
        )
    }
}

// ———————————————————————————— 底部按钮 ————————————————————————————

@Composable
private fun BottomPosterBar(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.00f to PaperBg.copy(alpha = 0f),
                        0.35f to PaperBg.copy(alpha = 0.92f),
                        1.00f to PaperBg,
                    ),
                ),
            )
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 22.dp, bottom = 10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFFF1ECE4))
                .quietClickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "生成时光长图",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF9A8574),
                letterSpacing = 0.3.sp,
            )
        }
    }
}
