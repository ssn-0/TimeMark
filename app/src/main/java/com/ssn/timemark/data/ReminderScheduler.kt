package com.ssn.timemark.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ssn.timemark.MainActivity
import com.ssn.timemark.R
import java.time.LocalDateTime

/**
 * 本地提醒调度：使用 AlarmManager 安排一次性提醒（无需额外权限，低功耗），
 * 通知文案保持安静温和；所有改节点的地方调用 [sync] 重新对齐闹钟。
 */
object ReminderScheduler {

    const val CHANNEL_ID = "timemark_reminders"
    const val ACTION_REMIND = "com.ssn.timemark.action.REMIND"
    const val ACTION_RESCHEDULE = "com.ssn.timemark.action.RESCHEDULE"
    const val EXTRA_NODE_ID = "node_id"
    const val EXTRA_TITLE = "title"
    const val EXTRA_MESSAGE = "message"

    private const val REMINDER_PREFS = "timemark_reminders"
    private const val KEY_IDS = "scheduled_ids"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "时光提醒",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "节点临近、当天或开始时的温和提醒"
            enableLights(false)
            enableVibration(true)
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    /** 是否拥有发送通知的权限（Android 13+ 需要运行时授权） */
    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /**
     * 根据当前节点列表重新安排全部提醒：
     * 先取消上一次登记的闹钟，再为每个有后续提醒的节点安排新的闹钟并记录。
     */
    fun sync(context: Context, nodes: List<TimeNode>, now: LocalDateTime = LocalDateTime.now()) {
        val app = context.applicationContext
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = app.getSharedPreferences(REMINDER_PREFS, Context.MODE_PRIVATE)
        val oldIds = prefs.getStringSet(KEY_IDS, emptySet()).orEmpty().toList()
        oldIds.forEach { id -> cancelOne(app, alarmManager, id) }

        val plans = ReminderPlanner.plans(nodes, now)
        plans.forEach { plan ->
            runCatching {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    plan.triggerAtMillis,
                    reminderIntent(app, plan),
                )
            }
        }
        prefs.edit()
            .putStringSet(KEY_IDS, plans.map { it.nodeId }.toSet())
            .apply()
    }

    private fun reminderIntent(context: Context, plan: ReminderPlanner.Plan): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMIND
            putExtra(EXTRA_NODE_ID, plan.nodeId)
            putExtra(EXTRA_TITLE, plan.title)
            putExtra(EXTRA_MESSAGE, plan.message)
        }
        return PendingIntent.getBroadcast(
            context,
            plan.nodeId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun cancelOne(context: Context, alarmManager: AlarmManager, nodeId: String) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMIND
            putExtra(EXTRA_NODE_ID, nodeId)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            nodeId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        runCatching { alarmManager.cancel(pending) }
        pending.cancel()
    }

    /** 发出温和的通知：点击后打开 App 并直接进入对应节点详情 */
    fun showNotification(context: Context, nodeId: String, title: String, message: String) {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NODE_ID, nodeId)
        }
        val pending = PendingIntent.getActivity(
            context,
            nodeId.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_timemark)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setColor(Color.parseColor("#D98A63"))
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(nodeId.hashCode(), notification)
        }
    }
}
