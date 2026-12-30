package dev.rollinkxx.openhands

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.fragment.app.FragmentActivity
import dev.rollinkxx.openhands.ui.OpenHandsApp
import dev.rollinkxx.openhands.ui.theme.OpenHandsTheme

class MainActivity : FragmentActivity() {
    private val openConversationId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        CrashLog.install(this)
        openConversationId.value = intent?.getStringExtra(AgentNotifications.EXTRA_CONVERSATION_ID)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            OpenHandsTheme {
                OpenHandsApp(initialConversationId = openConversationId.value)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openConversationId.value = intent.getStringExtra(AgentNotifications.EXTRA_CONVERSATION_ID)
    }
}
