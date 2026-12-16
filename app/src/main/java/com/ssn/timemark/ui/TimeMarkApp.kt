package com.ssn.timemark.ui

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ssn.timemark.TimeMarkViewModel
import com.ssn.timemark.data.BackupManager
import com.ssn.timemark.data.PosterRenderer
import com.ssn.timemark.data.PosterStore
import com.ssn.timemark.data.PosterStyle
import com.ssn.timemark.data.ReminderPreset
import com.ssn.timemark.data.ReminderScheduler
import com.ssn.timemark.data.TimeNode
import com.ssn.timemark.data.NodeDraft
import com.ssn.timemark.ui.components.PosterPreviewDialog
import com.ssn.timemark.ui.components.quietClickable
import com.ssn.timemark.ui.components.shadowSoft
import com.ssn.timemark.ui.detail.ConfirmDialog
import com.ssn.timemark.ui.detail.DetailScreen
import com.ssn.timemark.ui.editor.NewNodeSheet
import com.ssn.timemark.ui.home.BottomNavBar
import com.ssn.timemark.ui.home.HomeScreen
import com.ssn.timemark.ui.home.HomeTab
import com.ssn.timemark.ui.home.SettingsDialog
import com.ssn.timemark.ui.river.RiverScreen
import com.ssn.timemark.ui.theme.PaperBg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/** 抽屉保存时若覆盖了已有置顶，暂存草稿等待用户确认 */
private data class PendingSheetSave(val draft: NodeDraft, val editingId: String?)

/** 导入前等待用户确认的备份内容 */
private data class PendingImport(val json: String, val summary: BackupManager.ImportSummary)

/** 当前预览的长图对象：单个节点 或 整条长河（切换样式时据此重新生成） */
private sealed interface PosterTarget {
    data class Node(val nodeId: String) : PosterTarget
    data object River : PosterTarget
}

/**
 * 「时光节点」根组合：
 * 当下看板（搜索 / 左滑操作）/ 长河时间线 / 节点详情页 + 底部悬浮导航
 * + 新建 / 编辑节点抽屉 + 设置弹窗（备份与恢复、通知）+ 时光长图预览。
 */
@Composable
fun TimeMarkApp(
    viewModel: TimeMarkViewModel,
    openNodeId: String? = null,
    onOpenNodeHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(HomeTab.NOW) }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    // 空串表示未处于编辑 / 详情状态（避免可空 String 的保存兼容问题）
    var editingId by rememberSaveable { mutableStateOf("") }
    var detailId by rememberSaveable { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var today by remember { mutableStateOf(LocalDate.now()) }
    var posterFile by remember { mutableStateOf<File?>(null) }
    var posterTarget by remember { mutableStateOf<PosterTarget?>(null) }
    var posterBusy by remember { mutableStateOf(false) }
    var posterJob by remember { mutableStateOf<Job?>(null) }
    var pendingDetailPin by remember { mutableStateOf<TimeNode?>(null) }
    var pendingSheetSave by remember { mutableStateOf<PendingSheetSave?>(null) }
    var pendingImport by remember { mutableStateOf<PendingImport?>(null) }
    val nodes = viewModel.nodes

    val detailNode = if (detailId.isBlank()) null else nodes.firstOrNull { it.id == detailId }
    val editingNode = if (editingId.isBlank()) null else nodes.firstOrNull { it.id == editingId }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    // ——— 提醒通知权限 ———
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            runCatching { ReminderScheduler.sync(context, viewModel.nodes) }
            toast("提醒通知已开启")
        } else {
            toast("没有通知权限，提醒暂时无法送达")
        }
    }

    fun askNotificationIfNeeded(reminder: ReminderPreset) {
        if (reminder == ReminderPreset.NONE) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ReminderScheduler.hasNotificationPermission(context)
        ) {
            runCatching { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }

    // ——— 备份导出 / 导入 ———
    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val json = BackupManager.exportJson(context, viewModel.nodes)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("无法写入所选位置")
                    true
                }.getOrDefault(false)
            }
            toast(if (ok) "已导出 JSON 备份" else "导出失败，请换一个保存位置再试")
        }
    }

    val exportMarkdownLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val markdown = BackupManager.exportMarkdown(viewModel.nodes, today)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error("无法写入所选位置")
                    true
                }.getOrDefault(false)
            }
            toast(if (ok) "已导出 Markdown 手账" else "导出失败，请换一个保存位置再试")
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: throw BackupManager.ImportException("无法读取所选文件。")
                    PendingImport(text, BackupManager.inspectJson(text))
                }
            }
            result.onSuccess { pendingImport = it }
                .onFailure { error ->
                    toast(
                        (error as? BackupManager.ImportException)?.message
                            ?: "导入失败，请确认选择了正确的 JSON 备份",
                    )
                }
        }
    }

    fun launchExportJson() {
        runCatching { exportJsonLauncher.launch("timemark-backup-$today.json") }
            .onFailure { toast("无法打开文件选择器") }
    }

    fun launchExportMarkdown() {
        runCatching { exportMarkdownLauncher.launch("timemark-journal-$today.md") }
            .onFailure { toast("无法打开文件选择器") }
    }

    fun launchImport() {
        runCatching { importLauncher.launch(arrayOf("*/*")) }
            .onFailure { toast("无法打开文件选择器") }
    }

    // ——— 时光长图（四套版式；切换样式时按当前样式重新生成并记住选择） ———
    fun generatePosterFor(target: PosterTarget, style: PosterStyle) {
        posterTarget = target
        posterJob?.cancel()
        posterBusy = true
        posterJob = scope.launch {
            val file = withContext(Dispatchers.IO) {
                runCatching {
                    when (target) {
                        is PosterTarget.Node -> viewModel.nodes.firstOrNull { it.id == target.nodeId }?.let { node ->
                            PosterRenderer.renderNodePoster(context, node, today, style)
                        }
                        PosterTarget.River -> PosterRenderer.renderRiverPoster(context, viewModel.nodes, today, style)
                    }
                }.getOrNull()
            }
            if (!isActive) return@launch
            posterBusy = false
            if (file != null) {
                withContext(Dispatchers.IO) { runCatching { PosterStore.pruneOld(context) } }
                posterFile = file
            } else {
                toast("长图生成失败，请稍后再试")
            }
        }
    }

    fun generateNodePoster(node: TimeNode) {
        if (posterBusy) {
            toast("长图正在生成中，请稍候")
            return
        }
        generatePosterFor(PosterTarget.Node(node.id), viewModel.posterStyle)
    }

    fun generateRiverPoster() {
        if (posterBusy) {
            toast("长图正在生成中，请稍候")
            return
        }
        generatePosterFor(PosterTarget.River, viewModel.posterStyle)
    }

    // ——— 置顶（全局唯一，已有置顶时先确认是否覆盖） ———
    fun requestPin(node: TimeNode) {
        if (node.pinned) {
            viewModel.pinNode(node.id, false)
            toast("已取消置顶")
            return
        }
        val currentPinned = nodes.firstOrNull { it.pinned && it.id != node.id && !it.archived }
        if (currentPinned != null) {
            pendingDetailPin = node
        } else {
            viewModel.pinNode(node.id, true)
            toast("已置顶到首页")
        }
    }

    // ——— 抽屉保存 ———
    fun commitSheetSave(draft: NodeDraft, editing: String?) {
        sheetOpen = false
        editingId = ""
        if (editing != null) {
            val updated = viewModel.updateNode(editing, draft)
            toast(if (updated != null) "已更新「${updated.title}」" else "保存失败，请再试一次")
        } else {
            val node = viewModel.addNode(draft)
            detailId = ""
            tab = HomeTab.NOW
            toast("已安放「${node.title}」")
        }
        askNotificationIfNeeded(draft.reminder)
    }

    // 点击提醒通知进入：直接打开对应节点详情
    LaunchedEffect(openNodeId, nodes) {
        val targetId = openNodeId ?: return@LaunchedEffect
        val target = nodes.firstOrNull { it.id == targetId }
        if (target != null) {
            detailId = target.id
            editingId = ""
            sheetOpen = false
            onOpenNodeHandled()
        } else {
            onOpenNodeHandled()
        }
    }

    // 节点被删除或示例被重置后，自动退出找不到对应节点的详情页
    LaunchedEffect(detailId, nodes) {
        if (detailId.isNotBlank() && nodes.none { it.id == detailId }) {
            detailId = ""
        }
    }

    // 跨过午夜时自动刷新「还有 X 天 / 已过 X 天」
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            val now = LocalDate.now()
            if (now != today) today = now
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PaperBg),
    ) {
        if (detailNode != null) {
            // ——— 节点详情页（全屏，不显示底部导航） ———
            val node = detailNode
            DetailScreen(
                node = node,
                today = today,
                onBack = { detailId = "" },
                onEdit = {
                    editingId = node.id
                    sheetOpen = true
                },
                onTogglePin = { requestPin(node) },
                onSetArchived = { archived ->
                    viewModel.setArchived(node.id, archived)
                    toast(if (archived) "已归档到长河" else "已取回到「当下」")
                },
                onDelete = {
                    viewModel.deleteNode(node.id)
                    detailId = ""
                },
                onToggleChecklist = { itemId -> viewModel.toggleChecklistItem(node.id, itemId) },
                onAddChecklist = { text -> viewModel.addChecklistItem(node.id, text) },
                onUpdateChecklist = { itemId, text -> viewModel.updateChecklistItem(node.id, itemId, text) },
                onDeleteChecklist = { itemId -> viewModel.deleteChecklistItem(node.id, itemId) },
                onAddNote = { content, photos, createdAt ->
                    viewModel.addNote(node.id, content, photos, createdAt)
                },
                onUpdateNote = { noteId, content, photos, createdAt ->
                    viewModel.updateNote(node.id, noteId, content, photos, createdAt)
                },
                onDeleteNote = { noteId -> viewModel.deleteNote(node.id, noteId) },
                onSetNotePinned = { noteId, pinned -> viewModel.setNotePinned(node.id, noteId, pinned) },
                onGeneratePoster = { generateNodePoster(node) },
                onToast = { message -> toast(message) },
            )
        } else {
            when (tab) {
                HomeTab.NOW -> HomeScreen(
                    nodes = nodes,
                    today = today,
                    onOpenSettings = { showSettings = true },
                    onHeroClick = { node -> detailId = node.id },
                    onNodeClick = { node -> detailId = node.id },
                    onSetPinned = { node, pinned ->
                        viewModel.pinNode(node.id, pinned)
                        toast(if (pinned) "已置顶到首页" else "已取消置顶")
                    },
                    onEditNode = { node ->
                        editingId = node.id
                        sheetOpen = true
                    },
                    onDeleteNode = { node ->
                        viewModel.deleteNode(node.id)
                        if (detailId == node.id) detailId = ""
                    },
                )

                HomeTab.RIVER -> RiverScreen(
                    nodes = nodes,
                    today = today,
                    onOpenNode = { node -> detailId = node.id },
                    onGeneratePoster = { generateRiverPoster() },
                )
            }

            BottomNavBar(
                selected = tab,
                onSelect = { selected -> tab = selected },
                onAdd = {
                    editingId = ""
                    sheetOpen = true
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        // ——— 删除后的 5 秒撤销条（首页与详情页共用） ———
        val pendingDelete = viewModel.pendingDelete
        if (pendingDelete != null) {
            // 用帧时间自己计算 5 秒，不依赖系统动画时长缩放：
            // 即使设备关闭了动画（animator_duration_scale = 0），撤销窗口也不会缩成 0 毫秒。
            val undoProgress = remember(pendingDelete.token) { mutableFloatStateOf(1f) }
            LaunchedEffect(pendingDelete.token) {
                val startNanos = withFrameNanos { it }
                val totalNanos = 5_000_000_000f
                while (true) {
                    val frameNanos = withFrameNanos { it }
                    val remaining = 1f - ((frameNanos - startNanos) / totalNanos).coerceIn(0f, 1f)
                    undoProgress.floatValue = remaining
                    if (remaining <= 0f) break
                }
                // 只有仍是同一笔删除时才落定并提示，避免连续删除时误提示上一笔
                val current = viewModel.pendingDelete
                if (current != null && current.token == pendingDelete.token) {
                    viewModel.commitPendingDelete()
                    toast("已删除「${pendingDelete.node.title}」")
                }
            }
            UndoDeleteBar(
                title = pendingDelete.node.title,
                progress = { undoProgress.floatValue },
                onUndo = {
                    val restored = viewModel.undoDelete()
                    toast(if (restored != null) "已恢复「${restored.title}」" else "已恢复")
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 88.dp),
            )
        }

        // 新建 / 编辑节点半屏抽屉（在根层级展示，首页、长河与详情页共用）
        NewNodeSheet(
            visible = sheetOpen,
            today = today,
            editing = editingNode,
            knownTags = nodes.flatMap { it.tags }.distinct(),
            onDismiss = {
                sheetOpen = false
                editingId = ""
            },
            onSave = { draft ->
                val editing = editingId.takeIf { it.isNotBlank() }
                val otherPinned = if (draft.pinned) {
                    nodes.firstOrNull { it.pinned && it.id != editing && !it.archived }
                } else {
                    null
                }
                if (otherPinned != null) {
                    pendingSheetSave = PendingSheetSave(draft, editing)
                } else {
                    commitSheetSave(draft, editing)
                }
            },
        )
    }

    // ——— 置顶覆盖确认（详情页菜单触发） ———
    pendingDetailPin?.let { node ->
        val currentPinned = nodes.firstOrNull { it.pinned && it.id != node.id && !it.archived }
        ConfirmDialog(
            title = "覆盖当前置顶？",
            message = "「${currentPinned?.title.orEmpty()}」正在首页置顶，「${node.title}」会替换它。",
            confirmText = "改为置顶",
            onDismiss = { pendingDetailPin = null },
            onConfirm = {
                pendingDetailPin = null
                viewModel.pinNode(node.id, true)
                toast("已置顶到首页")
            },
        )
    }

    // ——— 置顶覆盖确认（新建 / 编辑抽屉保存时触发） ———
    pendingSheetSave?.let { save ->
        val otherPinned = nodes.firstOrNull { it.pinned && it.id != save.editingId && !it.archived }
        ConfirmDialog(
            title = "覆盖当前置顶？",
            message = "「${otherPinned?.title.orEmpty()}」正在首页置顶，保存后将改为置顶「${save.draft.title.trim()}」。",
            confirmText = "覆盖并保存",
            onDismiss = { pendingSheetSave = null },
            onConfirm = {
                pendingSheetSave = null
                commitSheetSave(save.draft, save.editingId)
            },
        )
    }

    // ——— 导入备份确认 ———
    pendingImport?.let { pending ->
        val summary = pending.summary
        ConfirmDialog(
            title = "导入这份备份？",
            message = "备份中包含 ${summary.nodeCount} 个节点、${summary.noteCount} 篇随笔与 ${summary.photoCount} 张照片。\n导入后会替换当前所有数据，且无法撤销。",
            confirmText = "导入并替换",
            onDismiss = { pendingImport = null },
            onConfirm = {
                pendingImport = null
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching { BackupManager.importJson(context, pending.json) }
                    }
                    result.onSuccess { imported ->
                        viewModel.replaceAll(imported)
                        detailId = ""
                        editingId = ""
                        sheetOpen = false
                        toast("已导入 ${imported.size} 个节点")
                    }.onFailure { error ->
                        toast(
                            (error as? BackupManager.ImportException)?.message
                                ?: "导入失败，请确认备份文件是否完整",
                        )
                    }
                }
            },
        )
    }

    // ——— 设置弹窗 ———
    if (showSettings) {
        SettingsDialog(
            nodeCount = nodes.size,
            noteCount = nodes.sumOf { it.notes.size },
            notificationGranted = ReminderScheduler.hasNotificationPermission(context),
            onDismiss = { showSettings = false },
            onResetSample = {
                viewModel.resetToSample(today)
                showSettings = false
                toast("已恢复示例数据")
            },
            onExportJson = {
                showSettings = false
                launchExportJson()
            },
            onExportMarkdown = {
                showSettings = false
                launchExportMarkdown()
            },
            onImportJson = {
                showSettings = false
                launchImport()
            },
            onRequestNotification = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    runCatching { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        .onFailure { toast("请在系统设置中开启通知权限") }
                } else {
                    toast("请在系统设置中开启通知权限")
                }
            },
        )
    }

    // ——— 时光长图预览（底部四胶囊切换样式） ———
    posterFile?.let { file ->
        PosterPreviewDialog(
            file = file,
            style = viewModel.posterStyle,
            busy = posterBusy,
            onSelectStyle = { style ->
                if (style != viewModel.posterStyle) {
                    viewModel.selectPosterStyle(style)
                    posterTarget?.let { target -> generatePosterFor(target, style) }
                }
            },
            onDismiss = {
                posterJob?.cancel()
                posterBusy = false
                posterFile = null
                posterTarget = null
            },
            onSaveToGallery = {
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { PosterStore.saveToGallery(context, file) }
                    toast(if (ok) "已保存到相册" else "保存失败，可以试试直接分享保存")
                }
            },
            onShare = { PosterStore.share(context, file) },
        )
    }
}

/** 底部撤销条：深炭色提示 + 5 秒暖杏进度细线 + 「撤销」按钮 */
@Composable
private fun UndoDeleteBar(
    title: String,
    progress: () -> Float,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .shadowSoft(18.dp, RoundedCornerShape(20.dp), Color(0x4D1E1812))
            .height(58.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF2B2926)),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Undo,
                    contentDescription = null,
                    tint = Color(0xFFF2EBE3),
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "已删除「$title」",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.95f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "5 秒内可撤销",
                    fontSize = 10.sp,
                    color = Color.White.copy(alpha = 0.42f),
                    letterSpacing = 0.5.sp,
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x2EE09A75))
                    .border(1.dp, Color(0x4DF0B08B), RoundedCornerShape(12.dp))
                    .quietClickable(onClick = onUndo)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "撤销",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFF4BC96),
                    letterSpacing = 1.sp,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(Color.White.copy(alpha = 0.07f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress().coerceIn(0f, 1f))
                    .height(3.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFFE6A17C), Color(0xFFD98A63)),
                        ),
                    ),
            )
        }
    }
}
