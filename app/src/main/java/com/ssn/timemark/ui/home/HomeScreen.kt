package com.ssn.timemark.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ssn.timemark.data.CalendarMode
import com.ssn.timemark.data.LunarCalendar
import com.ssn.timemark.data.NodeCategory
import com.ssn.timemark.data.NodeKind
import com.ssn.timemark.data.NodeMeta
import com.ssn.timemark.data.NodeTags
import com.ssn.timemark.data.NodeOrdering
import com.ssn.timemark.data.RepeatRule
import com.ssn.timemark.data.TimeMath
import com.ssn.timemark.data.TimeNode
import com.ssn.timemark.ui.components.CategoryBadge
import com.ssn.timemark.ui.components.CoverBackground
import com.ssn.timemark.ui.components.DialogButton
import com.ssn.timemark.ui.components.quietClickable
import com.ssn.timemark.ui.components.shadowSoft
import com.ssn.timemark.ui.detail.ConfirmDialog
import com.ssn.timemark.ui.theme.Apricot
import com.ssn.timemark.ui.theme.ApricotDeep
import com.ssn.timemark.ui.theme.ApricotLight
import com.ssn.timemark.ui.theme.ApricotSoft
import com.ssn.timemark.ui.theme.CardWhite
import com.ssn.timemark.ui.theme.Ink
import com.ssn.timemark.ui.theme.InkSecondary
import com.ssn.timemark.ui.theme.InkTertiary
import com.ssn.timemark.ui.theme.NumberInk
import com.ssn.timemark.ui.theme.PaperBg
import com.ssn.timemark.ui.theme.PaperWarm
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 首页「当下」看板：
 * 置顶主卡 + 近期节点列表（支持左滑置顶 / 编辑 / 删除、有封面的节点展示封面）+ 顶部搜索。
 */
@Composable
fun HomeScreen(
    nodes: List<TimeNode>,
    today: LocalDate,
    onOpenSettings: () -> Unit,
    onHeroClick: (TimeNode) -> Unit,
    onNodeClick: (TimeNode) -> Unit,
    onSetPinned: (TimeNode, Boolean) -> Unit,
    onEditNode: (TimeNode) -> Unit,
    onDeleteNode: (TimeNode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedTag by rememberSaveable { mutableStateOf("") }
    var revealedId by remember { mutableStateOf<String?>(null) }
    var pendingPin by remember { mutableStateOf<TimeNode?>(null) }
    var deletingNode by remember { mutableStateOf<TimeNode?>(null) }
    val focusRequester = remember { FocusRequester() }

    BackHandler(enabled = searchActive) {
        searchActive = false
        query = ""
    }
    LaunchedEffect(searchActive) {
        revealedId = null
        if (searchActive) {
            delay(200)
            runCatching { focusRequester.requestFocus() }
        }
    }

    val activeNodes = remember(nodes) { nodes.filter { !it.archived } }
    // 已有节点用到过的标签（筛选条只展示这些）与本月生日汇总
    val usedTags = remember(activeNodes) { NodeTags.usedTags(activeNodes) }
    val monthBirthdays = remember(activeNodes, today) { NodeMeta.birthdaysInMonth(activeNodes, today) }
    LaunchedEffect(usedTags) {
        if (selectedTag.isNotEmpty() && selectedTag !in usedTags) selectedTag = ""
    }
    val queryMatched = remember(activeNodes, query) { NodeOrdering.search(activeNodes, query) }
    val visibleNodes = remember(queryMatched, selectedTag) {
        if (selectedTag.isEmpty()) queryMatched else queryMatched.filter { selectedTag in it.tags }
    }
    // 置顶主卡：置顶节点（全局仅一个）。
    // 置顶是「钉在首页顶部」，按标签筛选时也保持展示（只跟随搜索关键词），不随标签一起被筛掉
    val hero = remember(queryMatched) { queryMatched.firstOrNull { it.pinned } }
    // 近期节点：除主卡外的其余节点，按「离今天多近」排序（见 NodeOrdering.orderRecent）
    val listNodes = remember(visibleNodes, hero, today) {
        NodeOrdering.orderRecent(visibleNodes.filter { it.id != hero?.id }, today)
    }

    LaunchedEffect(listNodes) {
        if (revealedId != null && listNodes.none { it.id == revealedId }) revealedId = null
    }

    fun requestPin(node: TimeNode) {
        revealedId = null
        if (node.pinned) {
            onSetPinned(node, false)
            return
        }
        val currentPinned = activeNodes.firstOrNull { it.pinned && it.id != node.id }
        if (currentPinned != null) {
            pendingPin = node
        } else {
            onSetPinned(node, true)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(PaperBg)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 132.dp),
    ) {
        item(key = "top-bar") {
            HomeTopBar(
                searchActive = searchActive,
                query = query,
                onQueryChange = { query = it },
                onOpenSearch = { searchActive = true },
                onCloseSearch = {
                    searchActive = false
                    query = ""
                },
                onOpenSettings = onOpenSettings,
                focusRequester = focusRequester,
            )
        }

        // 本月生日汇总：搜索栏下、置顶卡上方；当月没有生日则整条隐藏
        if (!searchActive && monthBirthdays.isNotEmpty()) {
            item(key = "month-birthdays") {
                MonthBirthdayCard(
                    items = monthBirthdays,
                    month = today.monthValue,
                    onOpen = { node ->
                        revealedId = null
                        onNodeClick(node)
                    },
                )
            }
        }

        if (hero != null) {
            item(key = "hero-${hero.id}") {
                Spacer(Modifier.height(14.dp))
                HeroCard(
                    node = hero,
                    today = today,
                    onClick = {
                        revealedId = null
                        onHeroClick(hero)
                    },
                )
            }
        }

        // 标签筛选条：只出现已有节点用到的标签；单选，再点一次恢复全部
        if (usedTags.isNotEmpty()) {
            item(key = "tag-filter") {
                TagFilterRow(
                    tags = usedTags,
                    selected = selectedTag,
                    onSelect = { tag -> selectedTag = if (selectedTag == tag) "" else tag },
                )
            }
        }

        if (visibleNodes.isEmpty()) {
            item(key = "empty") {
                Spacer(Modifier.height(if (usedTags.isNotEmpty()) 16.dp else 26.dp))
                when {
                    query.isNotBlank() -> EmptyHint(
                        text = "没有找到「${query.trim()}」",
                        subText = "试试换个关键词，或者搜索节点名称、标签、准备清单与随笔里的内容。",
                    )

                    selectedTag.isNotEmpty() -> EmptyHint(
                        text = "没有带「$selectedTag」标签的节点",
                        subText = "点一下上方已选的标签即可恢复全部节点。",
                    )

                    else -> EmptyHint(
                        text = "这里还很安静",
                        subText = "点击下方暖杏色的 + ，把值得记住的日子安放在这里。",
                    )
                }
            }
        } else {
            if (listNodes.isNotEmpty()) {
                item(key = "section-header") {
                    Spacer(
                        Modifier.height(
                            when {
                                usedTags.isNotEmpty() -> 14.dp
                                hero != null -> 26.dp
                                else -> 22.dp
                            },
                        ),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp)
                            .padding(top = 2.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (query.isNotBlank()) "搜索结果" else "近期节点",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "${listNodes.size}",
                            fontSize = 13.sp,
                            color = InkSecondary,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }
                items(items = listNodes, key = { it.id }) { node ->
                    SwipeRevealNodeCard(
                        node = node,
                        today = today,
                        revealed = revealedId == node.id,
                        onReveal = { revealedId = node.id },
                        onCollapse = { if (revealedId == node.id) revealedId = null },
                        onOpen = {
                            revealedId = null
                            onNodeClick(node)
                        },
                        onPin = { requestPin(node) },
                        onEdit = {
                            revealedId = null
                            onEditNode(node)
                        },
                        onDelete = {
                            revealedId = null
                            deletingNode = node
                        },
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }

    // 置顶唯一：已有置顶节点时提示是否覆盖
    pendingPin?.let { node ->
        val currentPinned = activeNodes.firstOrNull { it.pinned && it.id != node.id }
        ConfirmDialog(
            title = "覆盖当前置顶？",
            message = "「${currentPinned?.title.orEmpty()}」正在首页置顶，置顶「${node.title}」后会替换它。",
            confirmText = "改为置顶",
            onDismiss = { pendingPin = null },
            onConfirm = {
                pendingPin = null
                onSetPinned(node, true)
            },
        )
    }

    // 左滑删除前的二次确认
    deletingNode?.let { node ->
        ConfirmDialog(
            title = "删除「${node.title}」？",
            message = "准备清单、随笔与照片会一并移除；删除后 5 秒内可在底部点「撤销」找回。",
            confirmText = "删除",
            onDismiss = { deletingNode = null },
            onConfirm = {
                deletingNode = null
                onDeleteNode(node)
            },
        )
    }
}

@Composable
private fun HomeTopBar(
    searchActive: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    focusRequester: FocusRequester,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!searchActive) {
            Text(
                text = "时光节点",
                fontSize = 25.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                letterSpacing = 0.4.sp,
                modifier = Modifier.weight(1f),
            )
            TopIconButton(
                icon = Icons.Outlined.Search,
                contentDescription = "搜索",
                active = false,
                badge = false,
                onClick = onOpenSearch,
            )
            Spacer(Modifier.width(6.dp))
            TopIconButton(
                icon = Icons.Outlined.Settings,
                contentDescription = "设置",
                active = false,
                badge = false,
                onClick = onOpenSettings,
            )
        } else {
            // 搜索态：保留标题，搜索框只是右侧一段紧凑的胶囊，不再占满整行
            Text(
                text = "时光节点",
                fontSize = 25.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                letterSpacing = 0.4.sp,
            )
            Spacer(Modifier.width(12.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(CardWhite)
                    .border(1.dp, Color(0xFFF0EAE1), RoundedCornerShape(13.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = InkSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = "搜索节点、清单或随笔",
                            fontSize = 13.sp,
                            color = InkTertiary,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { if (it.length <= 30) onQueryChange(it) },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 14.sp, color = Ink),
                        cursorBrush = SolidColor(Apricot),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    )
                }
                if (query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .quietClickable { onQueryChange("") },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "清除关键词",
                            tint = InkSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.width(2.dp))
            Text(
                text = "取消",
                fontSize = 14.sp,
                color = InkSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .quietClickable(onClick = onCloseSearch)
                    .padding(horizontal = 6.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun TopIconButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    badge: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (active) ApricotSoft else Color.Transparent)
            .quietClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) ApricotDeep else Ink,
            modifier = Modifier.size(22.dp),
        )
        if (badge) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 5.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Apricot),
            )
        }
    }
}

/**
 * 首页置顶主卡（Hero Card）：
 * 柔和渐隐头图 + 距离 + 大号天数 + 日期 / 清单 / 随笔摘要 + 置顶图钉。
 */
@Composable
fun HeroCard(
    node: TimeNode,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val timing = remember(node, today) { TimeMath.timing(node, today) }
    val shape = RoundedCornerShape(24.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(172.dp)
            .shadowSoft(10.dp, shape, Color(0x1F6B5B4A))
            .clip(shape)
            .background(Color(0xFFF3EDE4))
            .quietClickable(onClick = onClick),
    ) {
        // 1. 封面背景（极光图 / 用户封面 / 内置暖调极光）
        CoverBackground(
            path = node.coverPath,
            preset = node.coverPreset,
            modifier = Modifier.matchParentSize(),
        )

        // 2. 暖白渐隐蒙层：左侧托住文字，右侧让封面透出来
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0xFFFBF5EC).copy(alpha = 0.97f),
                            0.40f to Color(0xFFFBF6EF).copy(alpha = 0.84f),
                            0.72f to Color(0xFFFCF8F3).copy(alpha = 0.32f),
                            1.00f to Color(0xFFFCF8F3).copy(alpha = 0.06f),
                        ),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to Color.Transparent,
                            0.55f to Color.Transparent,
                            1.00f to Color(0x59FBF7F1),
                        ),
                    ),
                ),
        )

        // 3. 文字内容
        Column(
            modifier = Modifier
                .matchParentSize()
                .padding(horizontal = 18.dp, vertical = 15.dp),
        ) {
            // 前缀 + 节点名称
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = heroPrefix(node, timing),
                    fontSize = 13.sp,
                    color = Ink.copy(alpha = 0.62f),
                    fontWeight = FontWeight.Normal,
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = node.title,
                    fontSize = 15.sp,
                    color = Ink,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(2.dp))

            // 大号天数
            when {
                node.kind == NodeKind.COUNTDOWN && timing.days == 0L -> {
                    Text(
                        text = "就是今天",
                        fontFamily = FontFamily.Serif,
                        fontSize = 36.sp,
                        lineHeight = 62.sp,
                        fontWeight = FontWeight.Light,
                        color = NumberInk,
                    )
                }

                node.kind == NodeKind.COUNTDOWN && timing.days < 0 -> {
                    Row {
                        Text(
                            text = "${-timing.days}",
                            fontFamily = FontFamily.Serif,
                            fontSize = 58.sp,
                            lineHeight = 62.sp,
                            fontWeight = FontWeight.Light,
                            color = NumberInk,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            modifier = Modifier.alignByBaseline(),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "天前",
                            fontSize = 15.sp,
                            color = InkSecondary,
                            modifier = Modifier.alignByBaseline(),
                        )
                    }
                }

                else -> {
                    Row {
                        Text(
                            text = "${abs(timing.days)}",
                            fontFamily = FontFamily.Serif,
                            fontSize = 58.sp,
                            lineHeight = 62.sp,
                            fontWeight = FontWeight.Light,
                            color = NumberInk,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            modifier = Modifier.alignByBaseline(),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "天",
                            fontSize = 16.sp,
                            color = InkSecondary,
                            modifier = Modifier.alignByBaseline(),
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            // 底部摘要 + 图钉
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = heroSummary(node, timing),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = Ink.copy(alpha = 0.58f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (node.pinned) {
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "已置顶",
                        tint = NumberInk.copy(alpha = 0.80f),
                        modifier = Modifier
                            .size(17.dp)
                            .rotate(32f),
                    )
                }
            }
        }
    }
}

private fun heroPrefix(node: TimeNode, timing: TimeMath.Timing): String = when {
    node.kind == NodeKind.COUNTDOWN && timing.days < 0 -> "回忆"
    node.kind == NodeKind.COUNTDOWN -> "距离"
    timing.days < 0 -> "等待开始"
    else -> "记录"
}

private fun heroSummary(node: TimeNode, timing: TimeMath.Timing): String {
    val parts = mutableListOf<String>()
    if (node.kind == NodeKind.COUNTDOWN) {
        parts += TimeMath.formatSolar(timing.date)
    } else {
        parts += TimeMath.formatSolar(timing.date) + "起"
    }
    if (node.checklist.isNotEmpty()) {
        parts += "准备清单 ${node.checklistDone}/${node.checklist.size}"
    }
    if (node.notes.isNotEmpty()) {
        parts += "随笔 ${node.notes.size}"
    }
    return parts.joinToString(" · ")
}

/**
 * 左滑露出操作按钮的节点卡片：置顶 / 取消置顶、编辑、删除。
 * 同一时间仅允许一张卡片展开（由首页的 revealedId 控制）。
 */
@Composable
private fun SwipeRevealNodeCard(
    node: TimeNode,
    today: LocalDate,
    revealed: Boolean,
    onReveal: () -> Unit,
    onCollapse: () -> Unit,
    onOpen: () -> Unit,
    onPin: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val actionsWidth = 186.dp
    val revealPx = with(density) { actionsWidth.toPx() }
    val offsetX = remember(node.id) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val settleSpring = spring<Float>(stiffness = Spring.StiffnessMediumLow)

    LaunchedEffect(revealed) {
        offsetX.animateTo(if (revealed) -revealPx else 0f, settleSpring)
    }

    Box(modifier = modifier.fillMaxWidth()) {
        // 底层操作区：滑开后从右侧露出
        Box(
            modifier = Modifier.matchParentSize(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(actionsWidth)
                    .clip(RoundedCornerShape(18.dp)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SwipeAction(
                    icon = Icons.Rounded.PushPin,
                    label = if (node.pinned) "取消置顶" else "置顶",
                    iconTint = Color(0xFFB97A55),
                    background = Color(0xFFF6E6DA),
                    rotateIcon = 32f,
                    modifier = Modifier.weight(1f),
                    onClick = onPin,
                )
                SwipeAction(
                    icon = Icons.Outlined.Edit,
                    label = "编辑",
                    iconTint = Color(0xFF6F8FA6),
                    background = Color(0xFFE9F0F4),
                    modifier = Modifier.weight(1f),
                    onClick = onEdit,
                )
                SwipeAction(
                    icon = Icons.Outlined.Delete,
                    label = "删除",
                    iconTint = Color(0xFFB4695B),
                    background = Color(0xFFF6E1DB),
                    modifier = Modifier.weight(1f),
                    onClick = onDelete,
                )
            }
        }

        // 上层卡片：跟随手指水平滑动
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .pointerInput(node.id) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                offsetX.snapTo((offsetX.value + dragAmount).coerceIn(-revealPx, 0f))
                            }
                        },
                        onDragEnd = {
                            val shouldOpen = offsetX.value < -revealPx * 0.35f
                            if (shouldOpen) {
                                onReveal()
                                scope.launch { offsetX.animateTo(-revealPx, settleSpring) }
                            } else {
                                onCollapse()
                                scope.launch { offsetX.animateTo(0f, settleSpring) }
                            }
                        },
                        onDragCancel = {
                            scope.launch { offsetX.animateTo(if (revealed) -revealPx else 0f, settleSpring) }
                        },
                    )
                },
        ) {
            NodeRowCard(
                node = node,
                today = today,
                onClick = { if (revealed) onCollapse() else onOpen() },
            )
        }
    }
}

@Composable
private fun SwipeAction(
    icon: ImageVector,
    label: String,
    iconTint: Color,
    background: Color,
    modifier: Modifier = Modifier,
    rotateIcon: Float = 0f,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(background)
            .quietClickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconTint,
            modifier = Modifier
                .size(19.dp)
                .rotate(rotateIcon),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = iconTint,
            maxLines = 1,
        )
    }
}

/**
 * 近期节点卡片：
 * - 普通节点：白卡 + 左侧细情绪色条 + 标题 / 副标题 + 右侧天数与清单进度徽标；
 * - 上传过封面的节点：像置顶主卡一样以渐隐封面为背景展示，右侧徽标加浅色衬底保证可读。
 */
@Composable
fun NodeRowCard(
    node: TimeNode,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val timing = remember(node, today) { TimeMath.timing(node, today) }
    val shape = RoundedCornerShape(18.dp)
    val hasCover = !node.coverPath.isNullOrBlank() || !node.coverPreset.isNullOrBlank()

    if (hasCover) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp)
                .shadowSoft(6.dp, shape, Color(0x146B5B4A))
                .clip(shape)
                .background(Color(0xFFF3EDE4))
                .quietClickable(onClick = onClick),
        ) {
            CoverBackground(
                path = node.coverPath,
                preset = node.coverPreset,
                modifier = Modifier.matchParentSize(),
            )
            // 暖白渐隐：左侧托住文字，右侧让封面透出来
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.00f to Color(0xFFFBF5EC).copy(alpha = 0.96f),
                                0.46f to Color(0xFFFBF6EF).copy(alpha = 0.86f),
                                0.78f to Color(0xFFFCF8F3).copy(alpha = 0.46f),
                                1.00f to Color(0xFFFCF8F3).copy(alpha = 0.20f),
                            ),
                        ),
                    ),
            )
            NodeRowContent(
                node = node,
                timing = timing,
                onCover = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp),
            )
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .shadowSoft(6.dp, shape, Color(0x146B5B4A))
                .clip(shape)
                .background(CardWhite)
                .quietClickable(onClick = onClick)
                .heightIn(min = 84.dp),
        ) {
            // 左侧细情绪色条
            Box(
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .width(5.dp)
                    .height(50.dp)
                    .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                    .background(node.mood.color),
            )
            Spacer(Modifier.width(13.dp))
            NodeRowContent(
                node = node,
                timing = timing,
                onCover = false,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun NodeRowContent(
    node: TimeNode,
    timing: TimeMath.Timing,
    onCover: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(end = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onCover) {
            Spacer(Modifier.width(17.dp))
        }
        // 标题 + 副标题
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 14.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!node.category.isCustom) {
                    CategoryBadge(category = node.category)
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = node.title,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (node.pinned) {
                    Spacer(Modifier.width(5.dp))
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "已置顶",
                        tint = Apricot,
                        modifier = Modifier
                            .size(12.dp)
                            .rotate(32f),
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = subtitleFor(node),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = if (onCover) Ink.copy(alpha = 0.66f) else InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(8.dp))

        // 右侧状态 + 清单进度徽标（有封面时加浅色衬底保证可读）
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .then(
                    if (onCover) {
                        Modifier
                            .background(CardWhite.copy(alpha = 0.74f))
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    } else {
                        Modifier
                    },
                ),
            horizontalAlignment = Alignment.End,
        ) {
            StatusBadge(node = node, timing = timing)
            if (node.checklist.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                ChecklistBadge(done = node.checklistDone, total = node.checklist.size)
            }
        }
    }
}

/** 卡片副标题：按照设计图文案规则拼接 */
private fun subtitleFor(node: TimeNode): String {
    val parts = mutableListOf<String>()
    if (node.kind == NodeKind.COUNTDOWN) {
        if (node.calendar == CalendarMode.LUNAR && node.lunarMonth != null && node.lunarDay != null) {
            parts += LunarCalendar.label(node.lunarMonth, node.lunarDay)
        } else {
            parts += TimeMath.formatSolar(TimeMath.parseDate(node.anchorDate))
        }
        if (node.repeat != RepeatRule.NONE) {
            parts += node.repeat.suffix
        }
        // 有重复规则时，清单进度交给右下角徽标展示，副标题保持简洁（与设计图的「妈妈的生日」一致）
        if (node.repeat == RepeatRule.NONE && node.checklist.isNotEmpty()) {
            parts += "准备清单 ${node.checklistDone}/${node.checklist.size}"
        }
        if (node.notes.isNotEmpty()) {
            parts += "随笔 ${node.notes.size} 篇"
        }
    } else {
        parts += TimeMath.formatSolar(TimeMath.parseDate(node.anchorDate)) + "起"
        if (node.notes.isNotEmpty()) {
            parts += "随笔 ${node.notes.size} 篇"
        }
        if (node.checklist.isNotEmpty()) {
            parts += "准备清单 ${node.checklistDone}/${node.checklist.size}"
        }
    }
    return parts.joinToString(" · ")
}

/** 右侧状态：还有 X 天 / 已过 X 天 / 就是今天 / 已结束 */
@Composable
private fun StatusBadge(node: TimeNode, timing: TimeMath.Timing) {
    val small = SpanStyle(fontSize = 12.sp, color = InkSecondary, fontWeight = FontWeight.Normal)
    val number = SpanStyle(
        fontSize = 23.sp,
        color = NumberInk,
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )
    val text = buildAnnotatedString {
        when {
            node.kind == NodeKind.COUNTDOWN && timing.days > 0 -> {
                withStyle(small) { append("还有 ") }
                withStyle(number) { append("${timing.days}") }
                withStyle(small) { append(" 天") }
            }

            node.kind == NodeKind.COUNTDOWN && timing.days == 0L -> {
                withStyle(SpanStyle(fontSize = 14.sp, color = Apricot, fontWeight = FontWeight.Medium)) {
                    append("就是今天")
                }
            }

            node.kind == NodeKind.COUNTDOWN -> {
                withStyle(SpanStyle(fontSize = 14.sp, color = InkSecondary, fontWeight = FontWeight.Medium)) {
                    append("已结束")
                }
            }

            timing.days >= 0 -> {
                withStyle(small) { append("已过 ") }
                withStyle(number) { append("${timing.days}") }
                withStyle(small) { append(" 天") }
            }

            else -> {
                withStyle(small) { append("还有 ") }
                withStyle(number) { append("${-timing.days}") }
                withStyle(small) { append(" 天开始") }
            }
        }
    }
    Text(text = text, maxLines = 1, softWrap = false)
}

/** 清单进度微标：浅杏底 ✓ 1/2 */
@Composable
fun ChecklistBadge(done: Int, total: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(ApricotSoft)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = ApricotDeep,
            modifier = Modifier.size(10.dp),
        )
        Spacer(Modifier.width(2.dp))
        Text(
            text = "$done/$total",
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Medium,
            color = ApricotDeep,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

@Composable
private fun EmptyHint(text: String, subText: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadowSoft(6.dp, RoundedCornerShape(20.dp), Color(0x106B5B4A))
            .clip(RoundedCornerShape(20.dp))
            .background(CardWhite)
            .padding(horizontal = 24.dp, vertical = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(ApricotSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = null,
                tint = ApricotLight,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(text = text, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Ink)
        Spacer(Modifier.height(6.dp))
        Text(
            text = subText,
            fontSize = 12.sp,
            lineHeight = 19.sp,
            color = InkSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

/** 设置弹窗：本地存储说明、备份导出 / 导入、通知状态与恢复示例数据（带二次确认） */
@Composable
fun SettingsDialog(
    nodeCount: Int,
    noteCount: Int,
    notificationGranted: Boolean,
    onDismiss: () -> Unit,
    onResetSample: () -> Unit,
    onExportJson: () -> Unit,
    onExportMarkdown: () -> Unit,
    onImportJson: () -> Unit,
    onRequestNotification: () -> Unit,
) {
    var confirming by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadowSoft(22.dp, RoundedCornerShape(26.dp), Color(0x336B5B4A))
                    .clip(RoundedCornerShape(26.dp))
                    .background(CardWhite)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 22.dp),
            ) {
                if (!confirming) {
                    Text(text = "设置", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "时光节点 · TimeMark",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = ApricotDeep,
                        letterSpacing = 0.3.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "所有节点、清单与随笔都只保存在这台设备上。安静、私密，不需要登录，也没有广告。",
                        fontSize = 13.sp,
                        lineHeight = 21.sp,
                        color = InkSecondary,
                    )
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(PaperWarm)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = "已安放 $nodeCount 个节点 · 写下 $noteCount 篇随笔",
                            fontSize = 13.sp,
                            color = Ink,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "备份与恢复",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                    )
                    Spacer(Modifier.height(4.dp))
                    SettingsActionRow(
                        icon = Icons.Outlined.FileDownload,
                        title = "导出 JSON 备份",
                        subtitle = "完整备份节点、清单、随笔与照片，可随时导回",
                        onClick = onExportJson,
                    )
                    SettingsActionRow(
                        icon = Icons.Outlined.Description,
                        title = "导出 Markdown 手账",
                        subtitle = "适合打印或放进自己的笔记里阅读",
                        onClick = onExportMarkdown,
                    )
                    SettingsActionRow(
                        icon = Icons.Outlined.FileUpload,
                        title = "导入 JSON 备份",
                        subtitle = "会用备份内容替换当前所有数据",
                        onClick = onImportJson,
                    )
                    Box(
                        modifier = Modifier
                            .padding(vertical = 6.dp)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0xFFF3EFE9)),
                    )
                    if (notificationGranted) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = null,
                                tint = Color(0xFFB49A85),
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "提醒通知已开启，会在节点的清晨轻轻提醒你。",
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = InkSecondary,
                            )
                        }
                    } else {
                        SettingsActionRow(
                            icon = Icons.Outlined.Notifications,
                            title = "开启提醒通知",
                            subtitle = "提醒已保存，但还需要通知权限才能送达",
                            onClick = onRequestNotification,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DialogButton(
                            text = "恢复示例数据",
                            filled = false,
                            modifier = Modifier.weight(1f),
                            onClick = { confirming = true },
                        )
                        DialogButton(
                            text = "完成",
                            filled = true,
                            modifier = Modifier.weight(1f),
                            onClick = onDismiss,
                        )
                    }
                } else {
                    Text(text = "恢复示例数据？", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "当前所有节点与随笔会被清除，并重新载入内置的示例节点。这个操作无法撤销。",
                        fontSize = 13.sp,
                        lineHeight = 21.sp,
                        color = InkSecondary,
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DialogButton(
                            text = "取消",
                            filled = false,
                            modifier = Modifier.weight(1f),
                            onClick = { confirming = false },
                        )
                        DialogButton(
                            text = "恢复",
                            filled = true,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onResetSample()
                                onDismiss()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .quietClickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(ApricotSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ApricotDeep,
                modifier = Modifier.size(17.dp),
            )
        }
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Ink,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = InkSecondary,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = Color(0xFFC9C4BC),
            modifier = Modifier.size(18.dp),
        )
    }
}

/** 本月生日汇总卡：搜索栏下、置顶卡上方的一条轻卡片，横向列出当月生日 */
@Composable
private fun MonthBirthdayCard(
    items: List<NodeMeta.MonthBirthday>,
    month: Int,
    onOpen: (TimeNode) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .shadowSoft(8.dp, RoundedCornerShape(22.dp), Color(0x146B5B4A))
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(listOf(Color(0xFFFFF7F0), Color(0xFFFDF0E4))),
            )
            .border(1.dp, Color(0xFFF4DFCF), RoundedCornerShape(22.dp))
            .padding(horizontal = 15.dp, vertical = 13.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(ApricotSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Cake,
                    contentDescription = null,
                    tint = ApricotDeep,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "本月生日",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                letterSpacing = 0.3.sp,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "${items.size} 位",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = ApricotDeep,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "${month} 月",
                fontSize = 11.sp,
                color = InkTertiary,
                letterSpacing = 1.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                BirthdayChip(item = item, onClick = { onOpen(item.node) })
            }
        }
    }
}

@Composable
private fun BirthdayChip(
    item: NodeMeta.MonthBirthday,
    onClick: () -> Unit,
) {
    val name = item.displayName
    val dateText = if (item.node.calendar == CalendarMode.LUNAR && item.node.lunarMonth != null && item.node.lunarDay != null) {
        "${LunarCalendar.label(item.node.lunarMonth, item.node.lunarDay)} · ${item.date.monthValue}月${item.date.dayOfMonth}日"
    } else {
        "${item.date.monthValue}月${item.date.dayOfMonth}日"
    }
    val countdownColor = if (item.days >= 0) ApricotDeep else InkSecondary
    val ageText = item.age?.let { age -> if (item.days >= 0) "将满 $age 岁" else "今年 $age 岁" }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(CardWhite.copy(alpha = 0.8f))
            .border(1.dp, Color(0xFFF5E4D6), RoundedCornerShape(16.dp))
            .quietClickable(onClick = onClick)
            .padding(start = 9.dp, end = 13.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color(0xFFF6DCCB)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.take(1),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFA9663F),
            )
        }
        Spacer(Modifier.width(9.dp))
        Column {
            Text(
                text = name,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = dateText,
                fontSize = 11.sp,
                color = InkSecondary,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = NodeMeta.birthdayCountdownLabel(item.days),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = countdownColor,
                maxLines = 1,
            )
            if (ageText != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = ageText,
                    fontSize = 10.5.sp,
                    color = InkTertiary,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 标签筛选条：横向滚动，单选；再点一次已选标签恢复全部 */
@Composable
private fun TagFilterRow(
    tags: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 2.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TagFilterChip(
            label = "全部",
            selected = selected.isEmpty(),
            onClick = { onSelect("") },
        )
        tags.forEach { tag ->
            TagFilterChip(
                // 标签统一带 # 前缀，与卡片上的类型徽标（如「旅行计划」）区分开
                label = "#$tag",
                selected = selected == tag,
                onClick = { onSelect(tag) },
            )
        }
    }
}

@Composable
private fun TagFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Apricot else CardWhite)
            .border(
                width = 1.dp,
                color = if (selected) Apricot else Color(0xFFEFE7DC),
                shape = RoundedCornerShape(16.dp),
            )
            .quietClickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) Color.White else InkSecondary,
            maxLines = 1,
        )
    }
}
