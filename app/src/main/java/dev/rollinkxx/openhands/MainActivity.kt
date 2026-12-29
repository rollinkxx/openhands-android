package dev.rollinkxx.openhands

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dev.rollinkxx.openhands.ui.OpenHandsApp
import dev.rollinkxx.openhands.ui.theme.OpenHandsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            OpenHandsTheme {
                OpenHandsApp()
            }
        }
    }
}
