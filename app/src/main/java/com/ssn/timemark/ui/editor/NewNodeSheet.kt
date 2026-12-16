package com.ssn.timemark.ui.editor

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ssn.timemark.data.CalendarMode
import com.ssn.timemark.data.ImageStore
import com.ssn.timemark.data.LunarCalendar
import com.ssn.timemark.data.MoodTone
import com.ssn.timemark.data.NodeCategory
import com.ssn.timemark.data.NodeDraft
import com.ssn.timemark.data.NodeKind
import com.ssn.timemark.data.NodeMeta
import com.ssn.timemark.data.NodeTags
import com.ssn.timemark.data.ReminderPreset
import com.ssn.timemark.data.RepeatRule
import com.ssn.timemark.data.TimeMath
import com.ssn.timemark.data.TimeNode
import com.ssn.timemark.ui.components.ChoiceDialog
import com.ssn.timemark.ui.components.DialogButton
import com.ssn.timemark.ui.components.PillSegmented
import com.ssn.timemark.ui.components.TinySwitch
import com.ssn.timemark.ui.components.WheelColumn
import com.ssn.timemark.ui.components.quietClickable
import com.ssn.timemark.ui.components.rememberCoverImage
import com.ssn.timemark.ui.components.shadowSoft
import com.ssn.timemark.ui.theme.Apricot
import com.ssn.timemark.ui.theme.ApricotDeep
import com.ssn.timemark.ui.theme.ApricotLight
import com.ssn.timemark.ui.theme.ApricotSoft
import com.ssn.timemark.ui.theme.CardWhite
import com.ssn.timemark.ui.theme.HairLine
import com.ssn.timemark.ui.theme.Ink
import com.ssn.timemark.ui.theme.InkSecondary
import com.ssn.timemark.ui.theme.InkTertiary
import com.ssn.timemark.ui.theme.PaperWarm
import com.ssn.timemark.ui.theme.ScrimColor
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

private enum class SheetPicker { DATE, REPEAT, REMINDER }

/**
 * 「新建节点」半屏抽屉（传入 [editing] 时复用为「编辑节点」）：
 * 底部圆角白卡 + 暗化遮罩，包含倒数日 / 正计时切换、名称、目标日期（公历 / 农历）、
 * 情绪色标、重复周期、提醒设置、置顶开关与封面图选择。
 */
@Composable
fun NewNodeSheet(
    visible: Boolean,
    today: LocalDate,
    editing: TimeNode? = null,
    knownTags: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (NodeDraft) -> Unit,
) {
    var draft by remember { mutableStateOf(NodeDraft(date = today.plusDays(90))) }
    var titleError by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<SheetPicker?>(null) }
    var showTagPicker by remember { mutableStateOf(false) }

    // 每次打开抽屉：新建从干净草稿开始，编辑则回填该节点的现有信息
    LaunchedEffect(visible, editing?.id) {
        if (visible) {
            draft = if (editing != null) draftFromNode(editing) else NodeDraft(date = today.plusDays(90))
            titleError = false
        } else {
            picker = null
            showTagPicker = false
        }
    }

    // 内容改变导致日期 / 文字变化时，自动收起校验错误
    BackHandler(enabled = visible) { onDismiss() }

    // 封面图选择器
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var importingCover by remember { mutableStateOf(false) }
    val coverLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            importingCover = true
            scope.launch {
                val savedPath = ImageStore.importCover(context, uri)
                importingCover = false
                if (savedPath != null) {
                    draft = draft.copy(coverPath = savedPath)
                } else {
                    Toast.makeText(context, "图片读取失败，请换一张试试", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun submit() {
        if (draft.title.isBlank()) {
            titleError = true
            return
        }
        onSave(draft.copy(title = draft.title.trim()))
    }

    // 键盘弹起时底部让出键盘高度；抽屉最高只到状态栏下方 10dp，
    // 这样内容再多（如生日节点 + 生日备忘）也不会顶到状态栏、把「取消 / 保存」挤出可点范围
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val statusBarTop = WindowInsets.statusBars.getTop(density)
    val maxSheetHeight = LocalConfiguration.current.screenHeightDp.dp -
        with(density) { statusBarTop.toDp() } - 10.dp

    Box(modifier = Modifier.fillMaxSize()) {
        // 暗化遮罩
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(200)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ScrimColor.copy(alpha = 0.34f))
                    .quietClickable { onDismiss() },
            )
        }

        // 底部半屏抽屉
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                initialOffsetY = { fullHeight -> fullHeight },
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 240, easing = FastOutLinearInEasing),
                targetOffsetY = { fullHeight -> fullHeight },
            ) + fadeOut(tween(160)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(CardWhite)
                    .quietClickable { /* 消费点击，避免穿透到遮罩 */ }
                    .then(if (imeVisible) Modifier else Modifier.navigationBarsPadding())
                    .imePadding(),
            ) {
                // 顶部拖拽把手
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 10.dp, bottom = 4.dp)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE6E1DA)),
                )

                // 顶部操作栏：取消 / 新建节点 / 保存
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 6.dp, bottom = 8.dp),
                ) {
                    Text(
                        text = if (editing == null) "新建节点" else "编辑节点",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    Text(
                        text = "取消",
                        fontSize = 16.sp,
                        color = InkSecondary,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .clip(RoundedCornerShape(8.dp))
                            .quietClickable { onDismiss() }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                    )
                    Text(
                        text = "保存",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (draft.title.isNotBlank()) Apricot else Apricot.copy(alpha = 0.45f),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .clip(RoundedCornerShape(8.dp))
                            .quietClickable { submit() }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                    )
                }

                // 中段内容单独滚动：顶部操作栏固定，不随内容滚走
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 12.dp),
                ) {
                    // 小标题：说明顶部这排是「节点类型」，与下方的标签不是一回事
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "节点类型",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = InkTertiary,
                            letterSpacing = 0.6.sp,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "决定倒数 / 重复规则与专属字段",
                            fontSize = 11.sp,
                            color = InkTertiary,
                        )
                    }
                    Spacer(Modifier.height(8.dp))

                // 事件类型：横向滚动的 chips（生日 / 纪念日 / 入职日 / 考试 / 旅行计划 / 自定义）
                // 打开时自动滚动到当前选中的类型，避免默认的「自定义」被挤在屏幕外
                val categoryListState = rememberLazyListState()
                LaunchedEffect(Unit) {
                    val index = NodeCategory.entries.indexOf(draft.category)
                    if (index > 0) categoryListState.scrollToItem(index)
                }
                LazyRow(
                    state = categoryListState,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    itemsIndexed(NodeCategory.entries, key = { _, category -> category.key }) { _, category ->
                        val selected = draft.category == category
                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (selected) Apricot else Color(0xFFF5F1EB))
                                .quietClickable {
                                    draft = NodeMeta.selectCategory(draft, category, today)
                                    if (titleError && draft.title.isNotBlank()) titleError = false
                                }
                                .padding(horizontal = 15.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = category.label,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) Color.White else InkSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Text(
                    text = draft.category.hint,
                    fontSize = 11.sp,
                    color = InkTertiary,
                    modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 9.dp),
                )
                Spacer(Modifier.height(12.dp))

                // 倒数日 / 正计时：仅允许切换方向的类型（纪念日 / 入职日 / 自定义）显示
                if (draft.category.kindSwitchable) {
                    PillSegmented(
                        options = NodeKind.entries.map { it.label },
                        selectedIndex = draft.kind.ordinal,
                        onSelect = { index ->
                            val newKind = NodeKind.entries[index]
                            var updated = draft.copy(kind = newKind)
                            // 切换到正计时时，若原目标日在未来，默认以「今天」作为开始日期
                            if (newKind == NodeKind.COUNT_UP && updated.date.isAfter(today)) {
                                updated = applyCalendarMode(
                                    updated.copy(date = today),
                                    updated.calendar == CalendarMode.LUNAR,
                                )
                            }
                            draft = updated
                        },
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(204.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                }

                // 节点名称输入卡片
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    BasicTextField(
                        value = draft.title,
                        onValueChange = { value ->
                            if (value.length <= 24) {
                                draft = draft.copy(title = value)
                                if (titleError && value.isNotBlank()) titleError = false
                            }
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontSize = 18.sp,
                            lineHeight = 24.sp,
                            color = Ink,
                            fontWeight = FontWeight.Normal,
                        ),
                        cursorBrush = SolidColor(Apricot),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { innerTextField ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                                    .shadowSoft(10.dp, RoundedCornerShape(16.dp), Color(0x246B5B4A))
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(CardWhite)
                                    .border(
                                        width = 1.dp,
                                        color = if (titleError) Apricot.copy(alpha = 0.75f) else Color(0xFFF0EAE1),
                                        shape = RoundedCornerShape(16.dp),
                                    )
                                    .padding(horizontal = 18.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (draft.title.isEmpty()) {
                                    Text(
                                        text = "给这个日子起个名字",
                                        fontSize = 17.sp,
                                        color = InkTertiary,
                                    )
                                }
                                innerTextField()
                            }
                        },
                    )
                    AnimatedVisibility(visible = titleError) {
                        Text(
                            text = "先给这个日子起个名字，再保存吧",
                            fontSize = 12.sp,
                            color = ApricotDeep,
                            modifier = Modifier.padding(start = 6.dp, top = 7.dp),
                        )
                    }
                }

                // 生日专属备忘（仅生日类型显示）：对方姓名 / 喜好 / 忌口 & 过敏 / 出生年份
                AnimatedVisibility(visible = draft.category.isBirthday) {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .padding(top = 14.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFFFFFBF7))
                            .border(1.dp, Color(0xFFF3E3D5), RoundedCornerShape(18.dp))
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "生日备忘",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ApricotDeep,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "选填 · 仅生日节点显示",
                                fontSize = 11.sp,
                                color = InkTertiary,
                            )
                        }
                        BirthdayFieldRow(
                            label = "对方姓名",
                            value = draft.birthdayPerson,
                            placeholder = "如：妈妈",
                            maxLength = 12,
                            onValueChange = { value ->
                                draft = NodeMeta.updateBirthdayPerson(draft, value)
                                if (titleError && draft.title.isNotBlank()) titleError = false
                            },
                        )
                        BirthdayFieldRow(
                            label = "喜好",
                            value = draft.birthdayLikes,
                            placeholder = "如：康乃馨、桂花糕",
                            maxLength = 40,
                            onValueChange = { value -> draft = draft.copy(birthdayLikes = value) },
                        )
                        BirthdayFieldRow(
                            label = "忌口 & 过敏",
                            value = draft.birthdayAvoid,
                            placeholder = "如：海鲜过敏",
                            maxLength = 40,
                            onValueChange = { value -> draft = draft.copy(birthdayAvoid = value) },
                        )
                        BirthdayFieldRow(
                            label = "出生年份",
                            value = draft.birthYear?.toString().orEmpty(),
                            placeholder = "选填，如 1968",
                            maxLength = 4,
                            numeric = true,
                            onValueChange = { value ->
                                draft = draft.copy(
                                    birthYear = value.filter { it.isDigit() }.take(4).toIntOrNull(),
                                )
                            },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // 设置项卡片
                Column(
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .fillMaxWidth()
                        .shadowSoft(8.dp, RoundedCornerShape(20.dp), Color(0x126B5B4A))
                        .clip(RoundedCornerShape(20.dp))
                        .background(CardWhite)
                        .padding(horizontal = 18.dp, vertical = 2.dp),
                ) {
                    // 目标日期（公历 / 农历）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (draft.kind == NodeKind.COUNTDOWN) "目标日期" else "开始日期",
                            fontSize = 15.sp,
                            color = Ink,
                            modifier = Modifier.weight(1f),
                        )
                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .quietClickable { picker = SheetPicker.DATE }
                                .padding(start = 8.dp, top = 2.dp, bottom = 2.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = dateLabel(draft),
                                    fontSize = 15.sp,
                                    color = Ink,
                                    maxLines = 1,
                                )
                                Spacer(Modifier.width(2.dp))
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "选择日期",
                                    tint = Color(0xFFC9C4BC),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TinySwitch(
                                    checked = draft.calendar == CalendarMode.LUNAR,
                                    onCheckedChange = { lunar -> applyCalendarMode(draft, lunar).let { draft = it } },
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(text = "（农历）", fontSize = 12.sp, color = InkSecondary)
                            }
                        }
                    }

                    SettingDivider()

                    // 情绪色标
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "情绪色标",
                            fontSize = 15.sp,
                            color = Ink,
                            modifier = Modifier.weight(1f),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MoodTone.entries.forEach { tone ->
                                MoodDot(
                                    tone = tone,
                                    selected = tone == draft.mood,
                                    onClick = { draft = draft.copy(mood = tone) },
                                )
                            }
                        }
                    }

                    SettingDivider()

                    // 重复周期
                    SettingLinkRow(
                        label = "重复周期",
                        value = draft.repeat.label,
                        onClick = { picker = SheetPicker.REPEAT },
                    )

                    SettingDivider()

                    // 提醒设置
                    SettingLinkRow(
                        label = "提醒设置",
                        value = draft.reminder.label,
                        onClick = { picker = SheetPicker.REMINDER },
                    )

                    SettingDivider()

                    // 标签（独立于节点类型，用于首页分组筛选；统一带 # 前缀，和类型徽标区分开）
                    SettingLinkRow(
                        label = "标签",
                        value = if (draft.tags.isEmpty()) {
                            "选择或添加"
                        } else {
                            draft.tags.joinToString(" ") { "#$it" }
                        },
                        onClick = { showTagPicker = true },
                    )
                    Text(
                        text = "标签独立于节点类型，用于首页按标签筛选分组；不选标签就不会出现在筛选条里。",
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = InkTertiary,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )

                    SettingDivider()

                    // 置顶到首页
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "置顶到首页",
                            fontSize = 15.sp,
                            color = Ink,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier.width(46.dp),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Switch(
                                checked = draft.pinned,
                                onCheckedChange = { checked -> draft = draft.copy(pinned = checked) },
                                modifier = Modifier.scale(0.84f),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = ApricotLight,
                                    checkedBorderColor = Color.Transparent,
                                    uncheckedThumbColor = Color.White,
                                    uncheckedTrackColor = Color(0xFFE8E3DB),
                                    uncheckedBorderColor = Color.Transparent,
                                ),
                            )
                        }
                    }

                    SettingDivider()

                    // 添加封面图
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(66.dp)
                            .quietClickable(enabled = !importingCover) { coverLauncher.launch("image/*") },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (draft.coverPath == null) "+ 添加封面图" else "+ 更换封面图",
                            fontSize = 15.sp,
                            color = InkSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        CoverPickerThumb(
                            coverPath = draft.coverPath,
                            importing = importingCover,
                            onRemove = { draft = draft.copy(coverPath = null) },
                        )
                    }
                }
                }
            }
        }
    }

    // ——— 弹窗：日期滚轮 / 重复周期 / 提醒设置 ———
    when (picker) {
        SheetPicker.DATE -> DateWheelDialog(
            initialCalendar = draft.calendar,
            initialDate = draft.date,
            initialLunarYear = draft.lunarYear,
            initialLunarMonth = draft.lunarMonth,
            initialLunarDay = draft.lunarDay,
            onDismiss = { picker = null },
            onConfirm = { calendar, solarDate, lunarYear, lunarMonth, lunarDay ->
                draft = if (calendar == CalendarMode.SOLAR) {
                    draft.copy(
                        date = solarDate,
                        calendar = CalendarMode.SOLAR,
                        lunarYear = null,
                        lunarMonth = null,
                        lunarDay = null,
                    )
                } else {
                    draft.copy(
                        date = solarDate,
                        calendar = CalendarMode.LUNAR,
                        lunarYear = lunarYear,
                        lunarMonth = lunarMonth,
                        lunarDay = lunarDay,
                        repeat = if (draft.repeat == RepeatRule.MONTHLY) RepeatRule.YEARLY else draft.repeat,
                    )
                }
                picker = null
            },
        )

        SheetPicker.REPEAT -> {
            // 农历节点只支持「不重复 / 每年」；每月重复仅用于公历
            val repeatOptions = if (draft.calendar == CalendarMode.LUNAR) {
                listOf(RepeatRule.NONE, RepeatRule.YEARLY)
            } else {
                RepeatRule.entries.toList()
            }
            ChoiceDialog(
                title = "重复周期",
                options = repeatOptions.map { it.label },
                selectedIndex = repeatOptions.indexOf(draft.repeat).coerceAtLeast(0),
                onSelect = { index ->
                    draft = draft.copy(repeat = repeatOptions[index])
                    picker = null
                },
                onDismiss = { picker = null },
            )
        }

        SheetPicker.REMINDER -> ChoiceDialog(
            title = "提醒设置",
            options = ReminderPreset.entries.map { it.label },
            selectedIndex = ReminderPreset.entries.indexOf(draft.reminder).coerceAtLeast(0),
            onSelect = { index ->
                draft = draft.copy(reminder = ReminderPreset.entries[index])
                picker = null
            },
            onDismiss = { picker = null },
        )

        null -> Unit
    }

    // ——— 弹窗：标签选择 ———
    if (showTagPicker) {
        TagPickerDialog(
            selected = draft.tags,
            candidates = NodeTags.candidates(knownTags, draft.tags),
            onChange = { tags -> draft = draft.copy(tags = tags) },
            onDismiss = { showTagPicker = false },
        )
    }
}

/** 编辑节点时把现有节点还原成抽屉里的草稿 */
private fun draftFromNode(node: TimeNode): NodeDraft {
    val date = TimeMath.parseDate(node.anchorDate)
    val lunar = if (node.calendar == CalendarMode.LUNAR) LunarCalendar.fromSolar(date) else null
    return NodeDraft(
        kind = node.kind,
        title = node.title,
        date = date,
        calendar = node.calendar,
        lunarYear = lunar?.year,
        lunarMonth = node.lunarMonth ?: lunar?.let { abs(it.month) },
        lunarDay = node.lunarDay ?: lunar?.day,
        mood = node.mood,
        repeat = node.repeat,
        reminder = node.reminder,
        pinned = node.pinned,
        coverPath = node.coverPath,
        category = node.category,
        tags = node.tags,
        birthdayPerson = node.birthdayPerson.orEmpty(),
        birthdayLikes = node.birthdayLikes.orEmpty(),
        birthdayAvoid = node.birthdayAvoid.orEmpty(),
        birthYear = node.birthYear,
    )
}

/** 农历开关切换：按当前所选公历日期对应的农历月日记下，便于每年重复时按农历推算 */
private fun applyCalendarMode(draft: NodeDraft, lunar: Boolean): NodeDraft {
    return if (lunar) {
        val info = LunarCalendar.fromSolar(draft.date)
        draft.copy(
            calendar = CalendarMode.LUNAR,
            lunarYear = info.year,
            lunarMonth = abs(info.month),
            lunarDay = info.day,
            repeat = if (draft.repeat == RepeatRule.MONTHLY) RepeatRule.YEARLY else draft.repeat,
        )
    } else {
        draft.copy(
            calendar = CalendarMode.SOLAR,
            lunarYear = null,
            lunarMonth = null,
            lunarDay = null,
        )
    }
}

private fun dateLabel(draft: NodeDraft): String {
    return if (draft.calendar == CalendarMode.SOLAR) {
        "${TimeMath.formatSolar(draft.date)}（公历）"
    } else {
        val info = LunarCalendar.fromSolar(draft.date)
        val year = draft.lunarYear ?: info.year
        val month = draft.lunarMonth ?: abs(info.month)
        val day = draft.lunarDay ?: info.day
        "${year}年农历${LunarCalendar.monthName(month)}${LunarCalendar.dayName(day)}（农历）"
    }
}

@Composable
private fun SettingDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(HairLine),
    )
}

@Composable
private fun SettingLinkRow(
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .quietClickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 15.sp,
            color = Ink,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            fontSize = 15.sp,
            color = InkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 196.dp),
        )
        Spacer(Modifier.width(2.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = Color(0xFFC9C4BC),
            modifier = Modifier.size(18.dp),
        )
    }
}

/** 生日专属备忘的一行：左侧字段名 + 右侧无边框输入框 */
@Composable
private fun BirthdayFieldRow(
    label: String,
    value: String,
    placeholder: String,
    maxLength: Int,
    numeric: Boolean = false,
    onValueChange: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = InkSecondary,
            modifier = Modifier.width(86.dp),
        )
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    fontSize = 13.sp,
                    color = InkTertiary.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = { input ->
                    if (input.length <= maxLength) onValueChange(input)
                },
                singleLine = true,
                textStyle = TextStyle(fontSize = 14.sp, color = Ink),
                cursorBrush = SolidColor(Apricot),
                keyboardOptions = if (numeric) {
                    KeyboardOptions(keyboardType = KeyboardType.Number)
                } else {
                    KeyboardOptions.Default
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun MoodDot(
    tone: MoodTone,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val haloSize by animateDpAsState(
        targetValue = if (selected) 32.dp else 18.dp,
        animationSpec = tween(160),
        label = "moodHalo",
    )
    val ringSize by animateDpAsState(
        targetValue = if (selected) 26.dp else 20.dp,
        animationSpec = tween(160),
        label = "moodRing",
    )
    Box(
        modifier = Modifier
            .size(35.dp)
            .clip(CircleShape)
            .quietClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // 选中光晕
        Box(
            modifier = Modifier
                .size(haloSize)
                .clip(CircleShape)
                .background(tone.color.copy(alpha = if (selected) 0.22f else 0f)),
        )
        // 白色间隔环（未选中时与色点同大，被色点覆盖）
        Box(
            modifier = Modifier
                .size(ringSize)
                .clip(CircleShape)
                .background(if (selected) CardWhite else tone.color),
        )
        // 色点
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(tone.color),
        )
    }
}

@Composable
private fun CoverPickerThumb(
    coverPath: String?,
    importing: Boolean,
    onRemove: () -> Unit,
) {
    if (coverPath == null) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(Color(0xFFF6F3EE)),
            contentAlignment = Alignment.Center,
        ) {
            if (importing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = Apricot,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Image,
                    contentDescription = "选择封面图",
                    tint = Color(0xFFC9C4BC),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    } else {
        val bitmap = rememberCoverImage(coverPath)
        Box(modifier = Modifier.size(50.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(PaperWarm),
                contentAlignment = Alignment.Center,
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "已选封面图",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Image,
                        contentDescription = null,
                        tint = ApricotLight,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (importing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(CardWhite.copy(alpha = 0.6f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Apricot,
                            strokeWidth = 2.dp,
                        )
                    }
                }
            }
            // 移除封面
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-2).dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Ink.copy(alpha = 0.72f))
                    .quietClickable(enabled = !importing, onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "移除封面图",
                    tint = Color.White,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

/**
 * 宣纸风日期滚轮弹窗：公历选年 / 月 / 日，农历选农历年 / 月 / 日；
 * 弹窗内也可以直接切换公历 / 农历，确认时返回实际公历日期与对应的农历信息。
 */
@Composable
fun DateWheelDialog(
    initialCalendar: CalendarMode,
    initialDate: LocalDate,
    initialLunarYear: Int?,
    initialLunarMonth: Int?,
    initialLunarDay: Int?,
    onDismiss: () -> Unit,
    onConfirm: (CalendarMode, LocalDate, Int?, Int?, Int?) -> Unit,
) {
    val today = remember { LocalDate.now() }
    val minYear = today.year - 30
    val maxYear = today.year + 30
    val years = remember(minYear, maxYear) { (minYear..maxYear).toList() }

    var mode by remember { mutableStateOf(initialCalendar) }
    var solarDate by remember { mutableStateOf(initialDate) }
    val initialLunar = remember { LunarCalendar.fromSolar(initialDate) }
    var lunarYear by remember {
        mutableIntStateOf((initialLunarYear ?: initialLunar.year).coerceIn(minYear, maxYear))
    }
    var lunarMonth by remember {
        mutableIntStateOf((initialLunarMonth ?: abs(initialLunar.month)).coerceIn(1, 12))
    }
    var lunarDay by remember {
        mutableIntStateOf((initialLunarDay ?: initialLunar.day).coerceIn(1, 30))
    }

    fun setSolar(year: Int, month: Int, day: Int) {
        val safeMonth = month.coerceIn(1, 12)
        val safeDay = day.coerceIn(1, YearMonth.of(year, safeMonth).lengthOfMonth())
        solarDate = LocalDate.of(year, safeMonth, safeDay)
    }

    fun switchMode(target: CalendarMode) {
        if (target == mode) return
        if (target == CalendarMode.LUNAR) {
            val info = LunarCalendar.fromSolar(solarDate)
            lunarYear = info.year.coerceIn(minYear, maxYear)
            lunarMonth = abs(info.month).coerceIn(1, 12)
            lunarDay = info.day.coerceIn(1, 30)
        } else {
            val converted = LunarCalendar.toSolar(lunarYear, lunarMonth, lunarDay)
            if (converted != null) {
                setSolar(
                    converted.year.coerceIn(minYear, maxYear),
                    converted.monthValue,
                    converted.dayOfMonth,
                )
            }
        }
        mode = target
    }

    fun confirm() {
        if (mode == CalendarMode.SOLAR) {
            onConfirm(CalendarMode.SOLAR, solarDate, null, null, null)
        } else {
            val converted = LunarCalendar.toSolar(lunarYear, lunarMonth, lunarDay) ?: return
            // 小月没有三十时会被回退到廿九，这里以实际农历日期为准回写
            val actual = LunarCalendar.fromSolar(converted)
            onConfirm(CalendarMode.LUNAR, converted, actual.year, abs(actual.month), actual.day)
        }
    }

    // 当前三列滚轮的选项与选中位置
    val yearItems = remember(years) { years.map { "${it}年" } }
    val monthItems = if (mode == CalendarMode.SOLAR) {
        remember { (1..12).map { "${it}月" } }
    } else {
        remember { (1..12).map { LunarCalendar.monthName(it) } }
    }
    val dayItems = if (mode == CalendarMode.SOLAR) {
        val length = YearMonth.of(solarDate.year, solarDate.monthValue).lengthOfMonth()
        remember(length) { (1..length).map { "${it}日" } }
    } else {
        remember { (1..30).map { LunarCalendar.dayName(it) } }
    }
    val yearIndex = if (mode == CalendarMode.SOLAR) {
        (solarDate.year - minYear).coerceIn(0, years.lastIndex)
    } else {
        (lunarYear - minYear).coerceIn(0, years.lastIndex)
    }
    val monthIndex = if (mode == CalendarMode.SOLAR) solarDate.monthValue - 1 else lunarMonth - 1
    val dayIndex = if (mode == CalendarMode.SOLAR) solarDate.dayOfMonth - 1 else lunarDay - 1

    val preview = if (mode == CalendarMode.SOLAR) {
        val l = LunarCalendar.fromSolar(solarDate)
        "对应农历 ${l.monthName}${l.dayName}"
    } else {
        LunarCalendar.toSolar(lunarYear, lunarMonth, lunarDay)
            ?.let { "对应公历 ${TimeMath.formatSolar(it)}" }
            ?: ""
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadowSoft(24.dp, RoundedCornerShape(26.dp), Color(0x336B5B4A))
                    .clip(RoundedCornerShape(26.dp))
                    .background(CardWhite)
                    .padding(horizontal = 16.dp, vertical = 20.dp),
            ) {
                Text(
                    text = "选择${if (mode == CalendarMode.SOLAR) "公历" else "农历"}日期",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                PillSegmented(
                    options = listOf("公历", "农历"),
                    selectedIndex = mode.ordinal,
                    onSelect = { index -> switchMode(CalendarMode.entries[index]) },
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(168.dp),
                    height = 36.dp,
                    corner = 11.dp,
                )
                Spacer(Modifier.height(8.dp))

                // 三列滚轮 + 居中的浅杏选中条
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp)
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ApricotSoft.copy(alpha = 0.72f)),
                    )
                    Row(modifier = Modifier.fillMaxSize()) {
                        WheelColumn(
                            items = yearItems,
                            selectedIndex = yearIndex,
                            onSelected = { index ->
                                val year = years[index]
                                if (mode == CalendarMode.SOLAR) {
                                    setSolar(year, solarDate.monthValue, solarDate.dayOfMonth)
                                } else {
                                    lunarYear = year
                                }
                            },
                            modifier = Modifier
                                .weight(1.25f)
                                .fillMaxHeight(),
                        )
                        WheelColumn(
                            items = monthItems,
                            selectedIndex = monthIndex,
                            onSelected = { index ->
                                if (mode == CalendarMode.SOLAR) {
                                    setSolar(solarDate.year, index + 1, solarDate.dayOfMonth)
                                } else {
                                    lunarMonth = index + 1
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                        WheelColumn(
                            items = dayItems,
                            selectedIndex = dayIndex,
                            onSelected = { index ->
                                if (mode == CalendarMode.SOLAR) {
                                    setSolar(solarDate.year, solarDate.monthValue, index + 1)
                                } else {
                                    lunarDay = (index + 1).coerceIn(1, 30)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }

                Text(
                    text = preview,
                    fontSize = 12.sp,
                    color = InkSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DialogButton(
                        text = "取消",
                        filled = false,
                        modifier = Modifier.weight(1f),
                        onClick = onDismiss,
                    )
                    DialogButton(
                        text = "确定",
                        filled = true,
                        modifier = Modifier.weight(1f),
                        onClick = { confirm() },
                    )
                }
            }
        }
    }
}
