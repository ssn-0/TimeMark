package com.ssn.timemark

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ssn.timemark.data.ReminderScheduler
import com.ssn.timemark.ui.TimeMarkApp
import com.ssn.timemark.ui.theme.TimeMarkTheme

class MainActivity : ComponentActivity() {

    private val viewModel: TimeMarkViewModel by viewModels()

    /** 点击提醒通知进入时要直接打开的节点 id（由 TimeMarkApp 消费后清空） */
    private var openNodeId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openNodeId = intent?.getStringExtra(ReminderScheduler.EXTRA_NODE_ID)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            TimeMarkTheme {
                TimeMarkApp(
                    viewModel = viewModel,
                    openNodeId = openNodeId,
                    onOpenNodeHandled = { openNodeId = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(ReminderScheduler.EXTRA_NODE_ID)?.let { openNodeId = it }
    }
}
