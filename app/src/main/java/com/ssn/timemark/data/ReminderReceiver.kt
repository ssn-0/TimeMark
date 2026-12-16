package com.ssn.timemark.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 提醒广播接收器：
 * - 收到闹钟时发出温和通知；
 * - 收到本地数据变化广播时重新安排全部提醒。
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ReminderScheduler.ACTION_REMIND -> {
                val nodeId = intent.getStringExtra(ReminderScheduler.EXTRA_NODE_ID) ?: return
                val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE) ?: "时光节点"
                val message = intent.getStringExtra(ReminderScheduler.EXTRA_MESSAGE) ?: "有一个日子值得记起。"
                ReminderScheduler.showNotification(context, nodeId, title, message)
            }

            ReminderScheduler.ACTION_RESCHEDULE -> {
                val repository = NodeRepository(context)
                ReminderScheduler.sync(context, repository.loadNodes())
            }
        }
    }
}

/** 开机或应用更新后，按照本地节点重新安排提醒闹钟 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> {
                val repository = NodeRepository(context)
                ReminderScheduler.sync(context, repository.loadNodes())
            }
        }
    }
}
