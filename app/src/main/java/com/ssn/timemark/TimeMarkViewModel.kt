package com.ssn.timemark

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.ssn.timemark.data.CalendarMode
import com.ssn.timemark.data.ChecklistItem
import com.ssn.timemark.data.ImageStore
import com.ssn.timemark.data.LunarCalendar
import com.ssn.timemark.data.NodeDraft
import com.ssn.timemark.data.NodeRepository
import com.ssn.timemark.data.NodeTags
import com.ssn.timemark.data.PosterStyle
import com.ssn.timemark.data.ReminderScheduler
import com.ssn.timemark.data.TimeMath
import com.ssn.timemark.data.TimeNode
import com.ssn.timemark.data.TimeNote
import java.time.LocalDate
import java.util.UUID

class TimeMarkViewModel(application: Application) : AndroidViewModel(application) {

    /** 刚删除、等待 5 秒撤销窗口的节点（首页与详情页共用） */
    data class PendingDelete(val node: TimeNode, val index: Int, val token: Long)

    private val repository = NodeRepository(application)

    /** 所有节点（按创建时间倒序，新建的排在最前；含已归档的回忆） */
    var nodes by mutableStateOf<List<TimeNode>>(emptyList())
        private set

    /** 待撤销的删除；为 null 表示当前没有撤销条 */
    var pendingDelete by mutableStateOf<PendingDelete?>(null)
        private set

    /** 长图样式偏好：节点长图与长河长图共用，记住上次选择 */
    var posterStyle by mutableStateOf(repository.loadPosterStyle())
        private set

    private var deleteToken = 0L

    init {
        nodes = repository.loadNodes().sortedByDescending { it.createdAt }
        resyncReminders()
    }

    /** 把新建抽屉的草稿保存为正式节点，并立即写入本地存储；置顶全局唯一 */
    fun addNode(draft: NodeDraft): TimeNode {
        val (lunarMonth, lunarDay) = resolveLunar(draft)
        val node = TimeNode(
            id = UUID.randomUUID().toString(),
            title = draft.title.trim(),
            kind = draft.kind,
            anchorDate = TimeMath.formatIso(draft.date),
            calendar = draft.calendar,
            lunarMonth = lunarMonth,
            lunarDay = lunarDay,
            repeat = draft.repeat,
            reminder = draft.reminder,
            mood = draft.mood,
            pinned = draft.pinned,
            coverPath = draft.coverPath,
            coverPreset = null,
            checklist = emptyList(),
            notes = emptyList(),
            archived = false,
            createdAt = System.currentTimeMillis(),
            category = draft.category,
            tags = NodeTags.sanitize(draft.tags),
            birthdayPerson = draft.birthdayPerson.trim().takeIf { it.isNotEmpty() },
            birthdayLikes = draft.birthdayLikes.trim().takeIf { it.isNotEmpty() },
            birthdayAvoid = draft.birthdayAvoid.trim().takeIf { it.isNotEmpty() },
            birthYear = draft.birthYear,
        )
        val updated = (nodes + node)
            .map { if (draft.pinned && it.id != node.id && it.pinned) it.copy(pinned = false) else it }
            .sortedByDescending { it.createdAt }
        nodes = updated
        repository.saveNodes(updated)
        resyncReminders()
        return node
    }

    /** 用编辑抽屉的草稿更新节点；保留清单、随笔、归档状态与创建时间；置顶全局唯一 */
    fun updateNode(id: String, draft: NodeDraft): TimeNode? {
        val (lunarMonth, lunarDay) = resolveLunar(draft)
        var result: TimeNode? = null
        mutateNode(id) { old ->
            val coverPreset = when {
                draft.coverPath != null -> null      // 选了新封面，不再用内置封面
                old.coverPath != null -> null        // 移除了原来的本地封面
                else -> old.coverPreset              // 未改动封面，保留内置极光等预设
            }
            old.copy(
                title = draft.title.trim(),
                kind = draft.kind,
                anchorDate = TimeMath.formatIso(draft.date),
                calendar = draft.calendar,
                lunarMonth = lunarMonth,
                lunarDay = lunarDay,
                repeat = draft.repeat,
                reminder = draft.reminder,
                mood = draft.mood,
                pinned = draft.pinned,
                coverPath = draft.coverPath,
                coverPreset = coverPreset,
                category = draft.category,
                tags = NodeTags.sanitize(draft.tags),
                birthdayPerson = draft.birthdayPerson.trim().takeIf { it.isNotEmpty() },
                birthdayLikes = draft.birthdayLikes.trim().takeIf { it.isNotEmpty() },
                birthdayAvoid = draft.birthdayAvoid.trim().takeIf { it.isNotEmpty() },
                birthYear = draft.birthYear,
            ).also { result = it }
        }
        if (draft.pinned) {
            val cleared = nodes.map { if (it.id != id && it.pinned) it.copy(pinned = false) else it }
            if (cleared != nodes) {
                nodes = cleared
                repository.saveNodes(cleared)
                result = cleared.firstOrNull { it.id == id } ?: result
            }
        }
        resyncReminders()
        return result
    }

    /** 清除当前节点并恢复内置示例数据 */
    fun resetToSample(today: LocalDate = LocalDate.now()) {
        commitPendingDelete()
        nodes = repository.resetToSample(today).sortedByDescending { it.createdAt }
        resyncReminders()
    }

    /** 用导入的备份整体替换当前节点 */
    fun replaceAll(imported: List<TimeNode>) {
        commitPendingDelete()
        val updated = imported.sortedByDescending { it.createdAt }
        nodes = updated
        repository.saveNodes(updated)
        resyncReminders()
    }

    /** 切换并记住长图样式 */
    fun selectPosterStyle(style: PosterStyle) {
        if (posterStyle == style) return
        posterStyle = style
        repository.savePosterStyle(style)
    }

    // ——— 准备清单 ———

    fun toggleChecklistItem(nodeId: String, itemId: String) = mutateNode(nodeId) { node ->
        node.copy(
            checklist = node.checklist.map { item ->
                if (item.id == itemId) item.copy(done = !item.done) else item
            },
        )
    }

    fun addChecklistItem(nodeId: String, text: String): ChecklistItem? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        val item = ChecklistItem(id = UUID.randomUUID().toString(), text = trimmed, done = false)
        mutateNode(nodeId) { it.copy(checklist = it.checklist + item) }
        return item
    }

    fun updateChecklistItem(nodeId: String, itemId: String, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        mutateNode(nodeId) { node ->
            node.copy(
                checklist = node.checklist.map { item ->
                    if (item.id == itemId) item.copy(text = trimmed) else item
                },
            )
        }
    }

    fun deleteChecklistItem(nodeId: String, itemId: String) = mutateNode(nodeId) { node ->
        node.copy(checklist = node.checklist.filterNot { it.id == itemId })
    }

    // ——— 时光随笔 ———

    /** 新增一篇随笔；[createdAt] 可由用户在「记一笔」里选择过去的时间，默认当前时刻 */
    fun addNote(
        nodeId: String,
        content: String,
        photos: List<String>,
        createdAt: Long = System.currentTimeMillis(),
    ): TimeNote? {
        val trimmed = content.trim()
        if (trimmed.isEmpty() && photos.isEmpty()) return null
        val note = TimeNote(
            id = UUID.randomUUID().toString(),
            content = trimmed,
            createdAt = createdAt,
            photos = photos.toList(),
        )
        mutateNode(nodeId) { it.copy(notes = it.notes + note) }
        return note
    }

    /** 编辑一篇已有随笔：保留 id、置顶状态与未移除的照片 */
    fun updateNote(
        nodeId: String,
        noteId: String,
        content: String,
        photos: List<String>,
        createdAt: Long,
    ): TimeNote? {
        val trimmed = content.trim()
        if (trimmed.isEmpty() && photos.isEmpty()) return null
        val old = nodes.firstOrNull { it.id == nodeId }?.notes?.firstOrNull { it.id == noteId } ?: return null
        val updatedNote = old.copy(
            content = trimmed,
            photos = photos.toList(),
            createdAt = createdAt,
        )
        mutateNode(nodeId) { node ->
            node.copy(notes = node.notes.map { if (it.id == noteId) updatedNote else it })
        }
        val removed = old.photos.filterNot { it in photos }
        if (removed.isNotEmpty()) {
            ImageStore.deleteLocalImages(getApplication(), removed)
        }
        return updatedNote
    }

    /** 删除一篇随笔，并清理它引用的本地照片 */
    fun deleteNote(nodeId: String, noteId: String) {
        val note = nodes.firstOrNull { it.id == nodeId }?.notes?.firstOrNull { it.id == noteId } ?: return
        mutateNode(nodeId) { node ->
            node.copy(notes = node.notes.filterNot { it.id == noteId })
        }
        ImageStore.deleteLocalImages(getApplication(), note.photos)
    }

    /** 置顶 / 取消置顶一篇随笔：可置顶多条，仅在所属月份内排最前 */
    fun setNotePinned(nodeId: String, noteId: String, pinned: Boolean) {
        mutateNode(nodeId) { node ->
            node.copy(
                notes = node.notes.map { note ->
                    if (note.id == noteId) note.copy(pinned = pinned) else note
                },
            )
        }
    }

    // ——— 置顶 / 归档 / 删除 ———

    /** 置顶或取消置顶；首页只允许一个置顶节点，置顶时会自动取消其它节点的置顶 */
    fun pinNode(nodeId: String, pinned: Boolean) {
        val updated = nodes.map { node ->
            when {
                node.id == nodeId -> node.copy(pinned = pinned && !node.archived)
                pinned && node.pinned -> node.copy(pinned = false)
                else -> node
            }
        }
        if (updated == nodes) return
        nodes = updated
        repository.saveNodes(updated)
    }

    fun setArchived(nodeId: String, archived: Boolean) {
        mutateNode(nodeId) { node ->
            node.copy(
                archived = archived,
                // 归档后不再出现在首页，也不应继续占用置顶位
                pinned = if (archived) false else node.pinned,
                completedAt = if (archived) System.currentTimeMillis() else null,
            )
        }
        resyncReminders()
    }

    /**
     * 删除节点（进入 5 秒撤销窗口）：
     * 立即从列表与存储中移除并重排提醒，但本地照片延迟到超时后才清理，
     * 这样窗口内点「撤销」可以把节点连同封面、清单、随笔与照片原样放回原位。
     */
    fun deleteNode(nodeId: String): TimeNode? {
        val index = nodes.indexOfFirst { it.id == nodeId }
        if (index < 0) return null
        // 连续删除时，上一笔直接落定
        commitPendingDelete()
        val node = nodes[index]
        val updated = nodes.toMutableList().apply { removeAt(index) }
        nodes = updated
        repository.saveNodes(updated)
        pendingDelete = PendingDelete(node = node, index = index, token = ++deleteToken)
        resyncReminders()
        return node
    }

    /** 撤销刚才的删除：按原位置、原内容恢复（含置顶状态） */
    fun undoDelete(): TimeNode? {
        val pending = pendingDelete ?: return null
        pendingDelete = null
        val restored = pending.node.copy(pinned = pending.node.pinned && !pending.node.archived)
        val updated = nodes.toMutableList()
        updated.add(pending.index.coerceIn(0, updated.size), restored)
        // 若期间已有别的节点被置顶，恢复原置顶节点时以它为准，保持首页置顶唯一
        val finalList = if (restored.pinned) {
            updated.map { if (it.id != restored.id && it.pinned) it.copy(pinned = false) else it }
        } else {
            updated
        }
        nodes = finalList
        repository.saveNodes(finalList)
        resyncReminders()
        return finalList.firstOrNull { it.id == restored.id }
    }

    /** 撤销窗口结束：彻底删除，并清理节点封面与随笔照片 */
    fun commitPendingDelete() {
        val pending = pendingDelete ?: return
        pendingDelete = null
        val imagePaths = buildList {
            add(pending.node.coverPath)
            pending.node.notes.forEach { note -> addAll(note.photos) }
        }
        ImageStore.deleteLocalImages(getApplication(), imagePaths)
    }

    // ——— 内部工具 ———

    /** 按节点列表重新安排本地提醒（删除 / 归档 / 改时间后都会调用） */
    private fun resyncReminders() {
        runCatching { ReminderScheduler.sync(getApplication(), nodes) }
    }

    private fun resolveLunar(draft: NodeDraft): Pair<Int?, Int?> {
        return if (draft.calendar == CalendarMode.LUNAR) {
            val fallback = LunarCalendar.fromSolar(draft.date)
            (draft.lunarMonth ?: fallback.month) to (draft.lunarDay ?: fallback.day)
        } else {
            null to null
        }
    }

    private fun mutateNode(id: String, transform: (TimeNode) -> TimeNode) {
        val index = nodes.indexOfFirst { it.id == id }
        if (index < 0) return
        val updated = nodes.toMutableList()
        updated[index] = transform(updated[index])
        nodes = updated
        repository.saveNodes(updated)
    }
}
