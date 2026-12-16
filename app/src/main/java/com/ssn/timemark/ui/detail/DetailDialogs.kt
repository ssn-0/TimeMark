package com.ssn.timemark.ui.detail

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ssn.timemark.data.ImageStore
import com.ssn.timemark.data.NodeKind
import com.ssn.timemark.data.TimeNode
import com.ssn.timemark.data.TimeNote
import com.ssn.timemark.ui.components.DialogButton
import com.ssn.timemark.ui.components.PhotoImage
import com.ssn.timemark.ui.components.WheelColumn
import com.ssn.timemark.ui.components.quietClickable
import com.ssn.timemark.ui.components.shadowSoft
import com.ssn.timemark.ui.theme.Apricot
import com.ssn.timemark.ui.theme.ApricotDeep
import com.ssn.timemark.ui.theme.ApricotSoft
import com.ssn.timemark.ui.theme.CardWhite
import com.ssn.timemark.ui.theme.HairLine
import com.ssn.timemark.ui.theme.Ink
import com.ssn.timemark.ui.theme.InkSecondary
import com.ssn.timemark.ui.theme.InkSecondary as InkMuted
import com.ssn.timemark.ui.theme.InkTertiary
import com.ssn.timemark.ui.theme.PaperWarm
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs

/** 清单新增 / 编辑弹窗的输入状态 */
data class ChecklistEditorState(
    val itemId: String? = null,
    val initialText: String = "",
) {
    val isEdit: Boolean get() = itemId != null
}

/** 通用确认弹窗（删除节点、删除清单项等） */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    cancelText: String = "取消",
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 36.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadowSoft(22.dp, RoundedCornerShape(24.dp), Color(0x336B5B4A))
                    .clip(RoundedCornerShape(24.dp))
                    .background(CardWhite)
                    .padding(horizontal = 22.dp, vertical = 22.dp),
            ) {
                Text(text = title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                Spacer(Modifier.height(9.dp))
                Text(text = message, fontSize = 13.sp, lineHeight = 21.sp, color = InkSecondary)
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DialogButton(
                        text = cancelText,
                        filled = false,
                        modifier = Modifier.weight(1f),
                        onClick = onDismiss,
                    )
                    DialogButton(
                        text = confirmText,
                        filled = true,
                        modifier = Modifier.weight(1f),
                        onClick = onConfirm,
                    )
                }
            }
        }
    }
}

/** 新增 / 编辑清单项弹窗 */
@Composable
fun ChecklistEditorDialog(
    state: ChecklistEditorState,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var text by remember(state.itemId) { mutableStateOf(state.initialText) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(160)
        runCatching { focusRequester.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadowSoft(22.dp, RoundedCornerShape(24.dp), Color(0x336B5B4A))
                    .clip(RoundedCornerShape(24.dp))
                    .background(CardWhite)
                    .padding(horizontal = 18.dp, vertical = 20.dp),
            ) {
                Text(
                    text = if (state.isEdit) "编辑清单项" else "添加清单项",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PaperWarm)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (text.isEmpty()) {
                        Text(text = "例如：确认酒店入住时间", fontSize = 15.sp, color = InkTertiary)
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { if (it.length <= 40) text = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 15.sp, color = Ink),
                        cursorBrush = SolidColor(Apricot),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            if (text.isNotBlank()) onConfirm(text.trim())
                        }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.isEdit && onDelete != null) {
                        DialogButton(
                            text = "删除",
                            filled = false,
                            modifier = Modifier.weight(1f),
                            contentColor = ApricotDeep,
                            onClick = onDelete,
                        )
                    }
                    DialogButton(
                        text = "取消",
                        filled = false,
                        modifier = Modifier.weight(1f),
                        onClick = onDismiss,
                    )
                    DialogButton(
                        text = if (state.isEdit) "保存" else "添加",
                        filled = true,
                        modifier = Modifier
                            .weight(1f)
                            .alpha(if (text.isNotBlank()) 1f else 0.5f),
                        onClick = { if (text.isNotBlank()) onConfirm(text.trim()) },
                    )
                }
            }
        }
    }
}

/** 详情页右上角「•••」菜单：编辑 / 置顶 / 归档 / 删除 */
@Composable
fun DetailMenuDialog(
    node: TimeNode,
    canArchive: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onTogglePin: () -> Unit,
    onSetArchived: (Boolean) -> Unit,
    onDeleteRequest: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 34.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadowSoft(22.dp, RoundedCornerShape(24.dp), Color(0x336B5B4A))
                    .clip(RoundedCornerShape(24.dp))
                    .background(CardWhite)
                    .padding(horizontal = 12.dp, vertical = 16.dp),
            ) {
                Text(
                    text = node.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
                Spacer(Modifier.height(8.dp))
                MenuRow(
                    icon = Icons.Outlined.Edit,
                    label = "编辑节点",
                    onClick = { onDismiss(); onEdit() },
                )
                // 已归档的回忆不再出现在首页，无需提供置顶
                if (!node.archived) {
                    MenuDivider()
                    MenuRow(
                        icon = Icons.Rounded.PushPin,
                        label = if (node.pinned) "取消置顶" else "置顶到首页",
                        rotateIcon = 32f,
                        onClick = { onDismiss(); onTogglePin() },
                    )
                }
                if (node.kind == NodeKind.COUNTDOWN && (canArchive || node.archived)) {
                    MenuDivider()
                    MenuRow(
                        icon = if (node.archived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                        label = if (node.archived) "取消归档" else "归档为回忆",
                        onClick = { onDismiss(); onSetArchived(!node.archived) },
                    )
                }
                MenuDivider()
                MenuRow(
                    icon = Icons.Outlined.Delete,
                    label = "删除节点",
                    tint = ApricotDeep,
                    onClick = { onDismiss(); onDeleteRequest() },
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(10.dp))
                        .quietClickable(onClick = onDismiss)
                        .padding(horizontal = 22.dp, vertical = 9.dp),
                ) {
                    Text(text = "取消", fontSize = 14.sp, color = InkSecondary)
                }
            }
        }
    }
}

@Composable
private fun MenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = Ink,
    rotateIcon: Float = 0f,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .quietClickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (tint == Ink) InkSecondary else tint,
            modifier = Modifier
                .size(20.dp)
                .rotate(rotateIcon),
        )
        Spacer(Modifier.width(12.dp))
        Text(text = label, fontSize = 15.sp, color = tint)
    }
}

@Composable
private fun MenuDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(1.dp)
            .background(HairLine),
    )
}

private const val MAX_NOTE_PHOTOS = 9

/**
 * 记一笔 / 编辑随笔弹窗：文字 + 最多 9 张本地照片 + 记录时间（默认此刻，可选过去时间）。
 * [editing] 不为空时进入编辑模式，保留原有置顶状态与未移除的照片。
 */
@Composable
fun NoteEditorDialog(
    onDismiss: () -> Unit,
    onSave: (String, List<String>, Long) -> Unit,
    editing: TimeNote? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(editing?.content.orEmpty()) }
    var photos by remember { mutableStateOf(editing?.photos?.toList() ?: emptyList()) }
    val addedPhotos = remember { mutableStateListOf<String>() }
    var importing by remember { mutableStateOf(false) }
    val openedAt = remember {
        editing?.let {
            Instant.ofEpochMilli(it.createdAt).atZone(ZoneId.systemDefault()).toLocalDateTime().withSecond(0).withNano(0)
        } ?: LocalDateTime.now()
    }
    var noteTime by remember { mutableStateOf(openedAt) }
    var showTimePicker by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    val photoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            importing = true
            scope.launch {
                val remaining = (MAX_NOTE_PHOTOS - photos.size).coerceAtLeast(0)
                val added = uris.take(remaining).mapNotNull { uri -> ImageStore.importNotePhoto(context, uri) }
                photos = photos + added
                addedPhotos += added
                importing = false
                if (added.size < uris.size) {
                    Toast.makeText(context, "照片最多添加 $MAX_NOTE_PHOTOS 张，其余已忽略", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        delay(180)
        runCatching { focusRequester.requestFocus() }
    }

    val canSave = text.isNotBlank() || photos.isNotEmpty()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadowSoft(22.dp, RoundedCornerShape(24.dp), Color(0x336B5B4A))
                    .clip(RoundedCornerShape(24.dp))
                    .background(CardWhite)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 18.dp),
            ) {
                Text(
                    text = if (editing == null) "记一笔" else "编辑随笔",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))

                // 记录时间：默认此刻，轻点可选择过去的日期与时刻
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PaperWarm)
                        .quietClickable { showTimePicker = true }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = Color(0xFFA58E7C),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(text = "记录时间", fontSize = 13.sp, color = InkSecondary)
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = formatPickedTime(noteTime, LocalDate.now()),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Ink,
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "选择记录时间",
                        tint = Color(0xFFC9C4BC),
                        modifier = Modifier.size(17.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))

                // 随笔正文
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 108.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFFF8F5F0))
                        .border(1.dp, Color(0xFFF0EAE1), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = "此刻想记下什么？一个念头、一段计划，\n或是一句想对未来的自己说的话。",
                            fontSize = 14.sp,
                            lineHeight = 22.sp,
                            color = InkTertiary,
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { if (it.length <= 500) text = it },
                        textStyle = TextStyle(fontSize = 14.sp, lineHeight = 22.sp, color = Ink),
                        cursorBrush = SolidColor(Apricot),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 84.dp)
                            .focusRequester(focusRequester),
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text(text = "照片碎片", fontSize = 12.sp, color = InkSecondary)
                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    photos.forEach { path ->
                        Box(modifier = Modifier.size(68.dp)) {
                            PhotoImage(
                                path = path,
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentDescription = "已添加的照片",
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 2.dp, y = (-2).dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Ink.copy(alpha = 0.72f))
                                    .quietClickable {
                                        photos = photos.filterNot { it == path }
                                        // 本次新加的照片可以立即删除；原有照片等保存时由数据层统一清理
                                        if (addedPhotos.remove(path)) {
                                            ImageStore.deleteLocalImages(context, listOf(path))
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "移除照片",
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                    if (photos.size < MAX_NOTE_PHOTOS) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(PaperWarm)
                                .quietClickable(enabled = !importing) { photoLauncher.launch("image/*") },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (importing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Apricot,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Outlined.AddPhotoAlternate,
                                        contentDescription = "添加照片",
                                        tint = Color(0xFFB9AB9B),
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(text = "添加照片", fontSize = 9.sp, color = InkSecondary)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DialogButton(
                        text = "取消",
                        filled = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (addedPhotos.isNotEmpty()) ImageStore.deleteLocalImages(context, addedPhotos.toList())
                            onDismiss()
                        },
                    )
                    DialogButton(
                        text = "保存",
                        filled = true,
                        modifier = Modifier
                            .weight(1f)
                            .alpha(if (canSave) 1f else 0.5f),
                        onClick = {
                            if (canSave) {
                                onSave(
                                    text.trim(),
                                    photos,
                                    noteTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    if (showTimePicker) {
        NoteTimePickerDialog(
            initial = noteTime,
            now = LocalDateTime.now(),
            onDismiss = { showTimePicker = false },
            onConfirm = { picked ->
                noteTime = picked
                showTimePicker = false
            },
        )
    }
}

/** 选择随笔的记录时间：日期滚轮（年 / 月 / 日）+ 时间滚轮（时 / 分），默认此刻，不能晚于当前时间 */
@Composable
fun NoteTimePickerDialog(
    initial: LocalDateTime,
    now: LocalDateTime,
    onDismiss: () -> Unit,
    onConfirm: (LocalDateTime) -> Unit,
) {
    val minYear = now.year - 5
    val years = remember(minYear, now.year) { (minYear..now.year).toList() }
    var year by remember { mutableIntStateOf(initial.year.coerceIn(minYear, now.year)) }
    var month by remember { mutableIntStateOf(initial.monthValue.coerceIn(1, 12)) }
    var day by remember {
        mutableIntStateOf(initial.dayOfMonth.coerceIn(1, YearMonth.of(year, month).lengthOfMonth()))
    }
    var hour by remember { mutableIntStateOf(initial.hour.coerceIn(0, 23)) }
    var minute by remember { mutableIntStateOf(initial.minute.coerceIn(0, 59)) }

    val maxDay = YearMonth.of(year, month).lengthOfMonth()
    LaunchedEffect(year, month) {
        if (day > maxDay) day = maxDay
    }

    val selected = LocalDateTime.of(year, month, day, hour, minute)
    val isFuture = selected.isAfter(now)
    val today = now.toLocalDate()

    val yearItems = remember(years) { years.map { "${it}年" } }
    val monthItems = remember { (1..12).map { "${it}月" } }
    val dayItems = remember(maxDay) { (1..maxDay).map { "${it}日" } }
    val hourItems = remember { (0..23).map { "%02d".format(it) } }
    val minuteItems = remember { (0..59).map { "%02d".format(it) } }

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
                Box(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "记录时间",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    Text(
                        text = "此刻",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = ApricotDeep,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .clip(RoundedCornerShape(8.dp))
                            .quietClickable {
                                year = now.year.coerceIn(minYear, now.year)
                                month = now.monthValue
                                day = now.dayOfMonth
                                hour = now.hour
                                minute = now.minute
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))

                // 日期滚轮：年 / 月 / 日
                WheelBox {
                    WheelColumn(
                        items = yearItems,
                        selectedIndex = years.indexOf(year).coerceAtLeast(0),
                        onSelected = { index -> year = years[index] },
                        modifier = Modifier
                            .weight(1.25f)
                            .fillMaxHeight(),
                        itemHeight = 40.dp,
                        verticalPadding = 64.dp,
                        activeTextSize = 17,
                        idleTextSize = 15,
                    )
                    WheelColumn(
                        items = monthItems,
                        selectedIndex = month - 1,
                        onSelected = { index -> month = index + 1 },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        itemHeight = 40.dp,
                        verticalPadding = 64.dp,
                        activeTextSize = 17,
                        idleTextSize = 15,
                    )
                    WheelColumn(
                        items = dayItems,
                        selectedIndex = (day - 1).coerceIn(0, dayItems.lastIndex),
                        onSelected = { index -> day = index + 1 },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        itemHeight = 40.dp,
                        verticalPadding = 64.dp,
                        activeTextSize = 17,
                        idleTextSize = 15,
                    )
                }

                Spacer(Modifier.height(6.dp))

                // 时间滚轮：时 : 分
                WheelBox {
                    Spacer(Modifier.weight(1f))
                    WheelColumn(
                        items = hourItems,
                        selectedIndex = hour,
                        onSelected = { index -> hour = index },
                        modifier = Modifier
                            .width(78.dp)
                            .fillMaxHeight(),
                        itemHeight = 40.dp,
                        verticalPadding = 64.dp,
                        activeTextSize = 17,
                        idleTextSize = 15,
                    )
                    Text(
                        text = ":",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = InkTertiary,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                    WheelColumn(
                        items = minuteItems,
                        selectedIndex = minute,
                        onSelected = { index -> minute = index },
                        modifier = Modifier
                            .width(78.dp)
                            .fillMaxHeight(),
                        itemHeight = 40.dp,
                        verticalPadding = 64.dp,
                        activeTextSize = 17,
                        idleTextSize = 15,
                    )
                    Spacer(Modifier.weight(1f))
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isFuture) "不能选择晚于此刻的时间" else formatPickedTime(selected, today),
                    fontSize = 12.sp,
                    color = if (isFuture) ApricotDeep else InkSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth(),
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
                        modifier = Modifier
                            .weight(1f)
                            .alpha(if (isFuture) 0.5f else 1f),
                        onClick = { if (!isFuture) onConfirm(selected) },
                    )
                }
            }
        }
    }
}

@Composable
private fun WheelBox(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(168.dp),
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
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** 记录时间的选择展示：今天 16:55 / 昨天 09:05 / 11月27日 19:20 / 2025年6月20日 12:00 */
internal fun formatPickedTime(dt: LocalDateTime, today: LocalDate): String {
    val date = dt.toLocalDate()
    val hm = "%02d:%02d".format(dt.hour, dt.minute)
    return when {
        date == today -> "今天 $hm"
        date == today.minusDays(1) -> "昨天 $hm"
        date.year == today.year -> "${date.monthValue}月${date.dayOfMonth}日 $hm"
        else -> "${date.year}年${date.monthValue}月${date.dayOfMonth}日 $hm"
    }
}

/** 全屏照片浏览：左右滑动切换、双指缩放；顶部显示进度与随笔时间，下方保留文案 / 所属节点与可点击的缩略图条 */
@Composable
fun PhotoViewerDialog(
    photos: List<String>,
    initialIndex: Int,
    timeLabel: String,
    noteContent: String,
    nodeLabel: String,
    onDismiss: () -> Unit,
) {
    if (photos.isEmpty()) return
    val pagerState = rememberPagerState(initialPage = initialIndex.coerceIn(0, photos.lastIndex)) { photos.size }
    val scope = rememberCoroutineScope()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF14110F))
                .quietClickable(onClick = onDismiss)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // 顶栏：关闭 · 随笔时间 · 当前进度
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .quietClickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = "关闭预览",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Text(
                    text = timeLabel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                if (photos.size > 1) {
                    Box(
                        modifier = Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${photos.size}",
                            fontSize = 12.sp,
                            letterSpacing = 1.sp,
                            color = Color.White.copy(alpha = 0.86f),
                        )
                    }
                } else {
                    Spacer(Modifier.width(40.dp))
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) { page ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF221C18))
                        .quietClickable(onClick = onDismiss),
                ) {
                    ZoomablePhoto(path = photos[page])
                }
            }

            // 随笔文案与所属节点
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 12.dp),
            ) {
                if (noteContent.isNotBlank()) {
                    Text(
                        text = noteContent,
                        fontSize = 15.sp,
                        lineHeight = 25.sp,
                        letterSpacing = 0.2.sp,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(Apricot),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = nodeLabel,
                        fontSize = 11.sp,
                        letterSpacing = 0.3.sp,
                        color = Color.White.copy(alpha = 0.5f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // 底部缩略图条
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "全部照片 · ${photos.size} 张",
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    color = Color.White.copy(alpha = 0.46f),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (photos.size > 1) "点击缩略图跳转" else "双指可放大查看",
                    fontSize = 10.sp,
                    color = Color.White.copy(alpha = 0.32f),
                )
            }
            if (photos.size > 1) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    itemsIndexed(photos) { index, path ->
                        val selected = index == pagerState.currentPage
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .alpha(if (selected) 1f else 0.46f)
                                .clip(RoundedCornerShape(12.dp))
                                .then(
                                    if (selected) Modifier.border(2.5.dp, Apricot, RoundedCornerShape(12.dp)) else Modifier,
                                )
                                .quietClickable {
                                    scope.launch { pagerState.animateScrollToPage(index) }
                                },
                        ) {
                            PhotoImage(
                                path = path,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(10.dp)),
                                contentDescription = "第 ${index + 1} 张照片缩略图",
                            )
                        }
                    }
                }
            }
            Text(
                text = if (photos.size > 1) "左右滑动切换 · 轻点空白处关闭" else "双指可放大查看 · 轻点空白处关闭",
                fontSize = 10.sp,
                letterSpacing = 0.5.sp,
                color = Color.White.copy(alpha = 0.32f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 12.dp),
            )
        }
    }
}

@Composable
private fun ZoomablePhoto(path: String) {
    var scale by remember(path) { mutableFloatStateOf(1f) }
    var offset by remember(path) { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
        scale = nextScale
        offset = if (nextScale > 1f) {
            Offset(offset.x + panChange.x, offset.y + panChange.y)
        } else {
            Offset.Zero
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .transformable(state = transformState),
        contentAlignment = Alignment.Center,
    ) {
        PhotoImage(
            path = path,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
            contentScale = ContentScale.Fit,
            contentDescription = "随笔照片",
        )
    }
}
