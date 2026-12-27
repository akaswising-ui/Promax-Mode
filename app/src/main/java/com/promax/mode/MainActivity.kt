package com.promax.mode

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.promax.mode.ui.GameSpaceScreen
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(11, 15, 25)
        window.navigationBarColor = android.graphics.Color.rgb(7, 13, 24)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF21D4D8),
                    secondary = Color(0xFF65E6E9),
                    background = Color(0xFF0B0F19),
                    surface = Color(0xFF111C2D),
                    onPrimary = Color(0xFF001A1B),
                    onBackground = Color(0xFFF4F7FC),
                    onSurface = Color(0xFFF4F7FC)
                )
            ) {
                Surface(color = Color(0xFF070D18)) {
                    GameSpaceScreen(this)
                }
            }
        }
    }
}
