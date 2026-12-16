package com.ssn.timemark.data

import android.content.Context
import android.util.Base64
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/**
 * 本地备份：JSON 全量备份（节点 + 清单 + 随笔 + 照片 base64）与 Markdown 可读导出。
 * 不联网、不上传，导出位置由用户通过系统文件选择器决定。
 */
object BackupManager {

    private const val BACKUP_VERSION = 1

    data class BackupPayload(
        val version: Int = BACKUP_VERSION,
        val exportedAt: Long = 0L,
        val nodes: List<TimeNode> = emptyList(),
        /** 本地照片路径 -> base64 内容（只包含 App 私有目录里存在的封面与随笔照片） */
        val photos: Map<String, String> = emptyMap(),
    )

    data class ImportSummary(
        val nodeCount: Int,
        val noteCount: Int,
        val photoCount: Int,
        val exportedAt: Long,
    )

    class ImportException(message: String) : Exception(message)

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val compactGson: Gson = Gson()

    /** 生成 JSON 备份文本（照片以 base64 内嵌，换机后可完整还原） */
    fun exportJson(
        context: Context,
        nodes: List<TimeNode>,
        now: Long = System.currentTimeMillis(),
    ): String {
        val photos = linkedMapOf<String, String>()
        nodes.forEach { node ->
            node.coverPath?.let { path -> readPhotoBase64(context, path)?.let { photos[path] = it } }
            node.notes.forEach { note ->
                note.photos.forEach { path -> readPhotoBase64(context, path)?.let { photos[path] = it } }
            }
        }
        return compactGson.toJson(
            BackupPayload(version = BACKUP_VERSION, exportedAt = now, nodes = nodes, photos = photos),
        )
    }

    private fun readPhotoBase64(context: Context, path: String): String? {
        if (path.startsWith("preset:")) return null
        val file = File(path)
        if (!file.exists()) return null
        val root = context.filesDir.canonicalPath + File.separator
        if (!file.canonicalPath.startsWith(root)) return null
        return runCatching { Base64.encodeToString(file.readBytes(), Base64.NO_WRAP) }.getOrNull()
    }

    /** 只解析并汇总备份内容，不写入任何数据；用于导入前的确认提示 */
    fun inspectJson(json: String): ImportSummary {
        val payload = parsePayload(json)
        return ImportSummary(
            nodeCount = payload.nodes.size,
            noteCount = payload.nodes.sumOf { it.notes.size },
            photoCount = payload.photos.size,
            exportedAt = payload.exportedAt,
        )
    }

    /**
     * 解析备份并把内嵌照片还原到 App 私有目录（封面 → covers/，其余 → notes/），
     * 同时把节点里的旧照片路径替换为新写入的文件路径。
     */
    fun importJson(context: Context, json: String): List<TimeNode> {
        val payload = parsePayload(json)
        val remapped = mutableMapOf<String, String>()
        val coverDir = File(context.filesDir, "covers").apply { mkdirs() }
        val noteDir = File(context.filesDir, "notes").apply { mkdirs() }
        val stamp = System.currentTimeMillis()

        payload.photos.forEach { (oldPath, base64) ->
            val bytes = runCatching { Base64.decode(base64, Base64.DEFAULT) }.getOrNull() ?: return@forEach
            val isCover = oldPath.replace('\\', '/').contains("/covers/")
            val dir = if (isCover) coverDir else noteDir
            val prefix = if (isCover) "cover" else "note"
            val file = File(dir, "${prefix}_imported_${stamp}_${remapped.size}.jpg")
            runCatching { file.writeBytes(bytes) }.onSuccess { remapped[oldPath] = file.absolutePath }
        }

        return payload.nodes.map { node ->
            node.copy(
                coverPath = node.coverPath?.let { old -> remapped[old] ?: old },
                notes = node.notes.map { note ->
                    note.copy(photos = note.photos.map { old -> remapped[old] ?: old })
                },
            )
        }
    }

    /** 解析备份文本（纯解析逻辑，非法内容抛出 [ImportException]） */
    fun parsePayload(json: String): BackupPayload {
        if (json.isBlank()) throw ImportException("备份文件是空的。")
        val payload = runCatching { gson.fromJson(json, BackupPayload::class.java) }.getOrNull()
            ?: throw ImportException("备份文件无法解析，请确认选择了正确的 JSON 备份。")
        val version = payload.version
        if (version <= 0 || version > BACKUP_VERSION) {
            throw ImportException("备份文件版本不受支持（v$version）。")
        }
        val rawNodes = payload.nodes
        if (rawNodes.isNullOrEmpty()) throw ImportException("备份文件里没有找到任何节点。")
        return BackupPayload(
            version = version,
            exportedAt = payload.exportedAt,
            nodes = rawNodes.filterNotNull().map { it.sanitized() },
            photos = payload.photos ?: emptyMap(),
        )
    }

    @Suppress("USELESS_ELVIS", "SENSELESS_COMPARISON", "UNNECESSARY_SAFE_CALL")
    private fun TimeNode.sanitized(): TimeNode = copy(
        id = id ?: UUID.randomUUID().toString(),
        title = title?.takeIf { it.isNotBlank() } ?: "未命名节点",
        anchorDate = anchorDate ?: TimeMath.formatIso(LocalDate.now()),
        kind = kind ?: NodeKind.COUNTDOWN,
        calendar = calendar ?: CalendarMode.SOLAR,
        repeat = repeat ?: RepeatRule.NONE,
        reminder = reminder ?: ReminderPreset.ONE_DAY,
        mood = mood ?: MoodTone.APRICOT,
        checklist = (checklist ?: emptyList()).filterNotNull().map { item ->
            ChecklistItem(
                id = item?.id ?: UUID.randomUUID().toString(),
                text = item?.text ?: "",
                done = item?.done ?: false,
            )
        },
        notes = (notes ?: emptyList()).filterNotNull().map { note ->
            TimeNote(
                id = note?.id ?: UUID.randomUUID().toString(),
                content = note?.content ?: "",
                createdAt = note?.createdAt ?: System.currentTimeMillis(),
                photos = (note?.photos ?: emptyList()).filterNotNull(),
                pinned = note?.pinned ?: false,
            )
        },
        category = category ?: NodeCategory.CUSTOM,
        tags = NodeTags.sanitize(tags),
        birthdayPerson = birthdayPerson?.trim()?.takeIf { it.isNotEmpty() },
        birthdayLikes = birthdayLikes?.trim()?.takeIf { it.isNotEmpty() },
        birthdayAvoid = birthdayAvoid?.trim()?.takeIf { it.isNotEmpty() },
        birthYear = birthYear?.takeIf { it in 1900..2100 },
    )

    /** 导出为 Markdown 手账文本：按日期倒序，含清单勾选状态与随笔 */
    fun exportMarkdown(
        nodes: List<TimeNode>,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val sorted = nodes.sortedWith(
            compareByDescending<TimeNode> { TimeMath.timing(it, today).date }
                .thenByDescending { it.createdAt },
        )
        val totalNotes = nodes.sumOf { it.notes.size }
        val sb = StringBuilder()
        sb.appendLine("# 时光节点 · 我的时间记录")
        sb.appendLine()
        sb.appendLine("> 你已在这里安放了 ${nodes.size} 个重要日子，写下 $totalNotes 篇随笔。")
        sb.appendLine()

        sorted.forEach { node ->
            val timing = TimeMath.timing(node, today)
            sb.appendLine("## ${node.title}")
            sb.appendLine()
            sb.appendLine("- 类型：${node.category.fullName}")
            if (node.tags.isNotEmpty()) {
                sb.appendLine("- 标签：${node.tags.joinToString("、")}")
            }
            sb.appendLine("- 计时：${if (node.kind == NodeKind.COUNTDOWN) "倒数日" else "正计时"}")
            val repeatPart = if (node.repeat != RepeatRule.NONE) "（${node.repeat.suffix}）" else ""
            val calendarPart = if (node.calendar == CalendarMode.LUNAR && node.lunarMonth != null && node.lunarDay != null) {
                " · 农历${LunarCalendar.monthName(node.lunarMonth)}${LunarCalendar.dayName(node.lunarDay)}"
            } else {
                ""
            }
            sb.appendLine("- 日期：${TimeMath.formatSolar(timing.date)}$calendarPart$repeatPart")
            sb.appendLine("- 状态：${statusText(node, timing)}")
            sb.appendLine("- ${TimeMath.createdLabel(node, zone)}")
            if (node.isBirthday) {
                val memo = buildList {
                    node.birthdayPerson?.let { add("姓名：$it") }
                    node.birthdayLikes?.let { add("喜好：$it") }
                    node.birthdayAvoid?.let { add("忌口与过敏：$it") }
                    node.birthYear?.let { add("出生年份：$it") }
                }
                if (memo.isNotEmpty()) sb.appendLine("- 生日备忘：${memo.joinToString(" · ")}")
            }
            if (node.pinned) sb.appendLine("- 置顶：是")
            if (node.archived) sb.appendLine("- 已归档为回忆")
            if (node.checklist.isNotEmpty()) {
                sb.appendLine()
                sb.appendLine("### 准备清单（${node.checklistDone}/${node.checklist.size}）")
                sb.appendLine()
                node.checklist.forEach { item ->
                    sb.appendLine("- [${if (item.done) "x" else " "}] ${item.text}")
                }
            }
            if (node.notes.isNotEmpty()) {
                sb.appendLine()
                sb.appendLine("### 时光随笔（${node.notes.size} 篇）")
                node.notes.sortedWith(
                    compareByDescending<TimeNote> { it.pinned }.thenByDescending { it.createdAt },
                ).forEach { note ->
                    sb.appendLine()
                    val pinPrefix = if (note.pinned) "📌 置顶 · " else ""
                    sb.appendLine("**$pinPrefix${TimeMath.noteDateLabel(note.createdAt, today, zone)}**")
                    sb.appendLine()
                    if (note.content.isNotBlank()) {
                        sb.appendLine(note.content)
                        sb.appendLine()
                    }
                    if (note.photos.isNotEmpty()) {
                        sb.appendLine("（含 ${note.photos.size} 张照片）")
                        sb.appendLine()
                    }
                }
            }
            sb.appendLine()
            sb.appendLine("---")
            sb.appendLine()
        }
        sb.appendLine("*由「时光节点 TimeMark」导出 · ${TimeMath.formatSolar(today)}*")
        return sb.toString()
    }

    private fun statusText(node: TimeNode, timing: TimeMath.Timing): String =
        if (node.kind == NodeKind.COUNTDOWN) {
            when {
                node.archived -> "已归档的回忆"
                timing.days > 0 -> "还有 ${timing.days} 天"
                timing.days == 0L -> "就是今天"
                else -> "已过去 ${-timing.days} 天"
            }
        } else {
            if (timing.days >= 0) "已过 ${timing.days} 天" else "还有 ${-timing.days} 天开始"
        }
}
