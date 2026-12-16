package com.ssn.timemark.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.time.LocalDate

/**
 * 纯本地存储：SharedPreferences + JSON。
 * 首次启动时写入示例数据；之后所有修改都整体序列化保存在本机，重开 App 不会丢失。
 */
class NodeRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()
    private val listType = object : TypeToken<List<TimeNode>>() {}.type

    fun loadNodes(today: LocalDate = LocalDate.now()): List<TimeNode> {
        val raw = prefs.getString(KEY_NODES, null)
        if (raw.isNullOrBlank()) {
            return resetToSample(today)
        }
        return runCatching {
            val parsed: List<TimeNode>? = gson.fromJson(raw, listType)
            parsed.orEmpty().map { it.sanitized() }
        }.getOrElse {
            // 数据损坏时回退到示例数据，避免白屏
            resetToSample(today)
        }
    }

    fun saveNodes(nodes: List<TimeNode>) {
        prefs.edit().putString(KEY_NODES, gson.toJson(nodes)).apply()
    }

    fun resetToSample(today: LocalDate = LocalDate.now()): List<TimeNode> {
        val sample = SampleData.build(today)
        saveNodes(sample)
        return sample
    }

    /** 上次选择的长图样式（节点长图与长河长图共用） */
    fun loadPosterStyle(): PosterStyle = PosterStyle.fromKey(prefs.getString(KEY_POSTER_STYLE, null))

    fun savePosterStyle(style: PosterStyle) {
        prefs.edit().putString(KEY_POSTER_STYLE, style.key).apply()
    }

    @Suppress("USELESS_ELVIS", "SENSELESS_COMPARISON")
    private fun TimeNode.sanitized(): TimeNode = copy(
        title = title ?: "未命名节点",
        anchorDate = anchorDate ?: TimeMath.formatIso(LocalDate.now()),
        kind = kind ?: NodeKind.COUNTDOWN,
        calendar = calendar ?: CalendarMode.SOLAR,
        repeat = repeat ?: RepeatRule.NONE,
        reminder = reminder ?: ReminderPreset.ONE_DAY,
        mood = mood ?: MoodTone.APRICOT,
        checklist = checklist ?: emptyList(),
        notes = notes ?: emptyList(),
        category = category ?: NodeCategory.CUSTOM,
        tags = NodeTags.sanitize(tags),
        birthdayPerson = birthdayPerson?.trim()?.takeIf { it.isNotEmpty() },
        birthdayLikes = birthdayLikes?.trim()?.takeIf { it.isNotEmpty() },
        birthdayAvoid = birthdayAvoid?.trim()?.takeIf { it.isNotEmpty() },
        birthYear = birthYear?.takeIf { it in 1900..2100 },
    )

    companion object {
        private const val PREFS_NAME = "timemark_store"
        private const val KEY_NODES = "nodes_json"
        private const val KEY_POSTER_STYLE = "poster_style"
    }
}
