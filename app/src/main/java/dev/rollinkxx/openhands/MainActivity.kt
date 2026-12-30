package dev.rollinkxx.openhands

import android.graphics.Color
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.rollinkxx.openhands.ui.OpenHandsApp
import dev.rollinkxx.openhands.ui.theme.OpenHandsTheme

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        dev.rollinkxx.openhands.data.CrashReporter.init(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            OpenHandsTheme {
                OpenHandsApp()
            }
        }
    }
}
