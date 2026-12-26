package com.promax.mode

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.promax.mode.data.GameAppRepository
import com.promax.mode.ui.GameHubScreen
import com.promax.mode.ui.PromaxGameSpaceTheme

/**
 * Dedicated visual Game Hub entry point. The original MainActivity is retained
 * for Voice Studio, file tools, access settings and the existing game library.
 */
class GameSpaceActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(7, 12, 24)
        window.navigationBarColor = android.graphics.Color.rgb(8, 15, 29)
        setContent {
            PromaxGameSpaceTheme {
                GameHubScreen(
                    savedPackages = GameAppRepository.savedPackages(this),
                    onOpenLibrary = {
                        startActivity(
                            Intent(this, MainActivity::class.java)
                                .putExtra(MainActivity.EXTRA_OPEN_GAME_LIBRARY, true)
                        )
                    },
                    onOpenVoiceStudio = {
                        startActivity(
                            Intent(this, MainActivity::class.java)
                                .putExtra(MainActivity.EXTRA_OPEN_VOICE_STUDIO, true)
                        )
                    },
                    onOpenProfile = {
                        startActivity(
                            Intent(this, MainActivity::class.java)
                                .putExtra(MainActivity.EXTRA_OPEN_ACCESS, true)
                        )
                    },
                    onLaunchGame = ::launchGame
                )
            }
        }
    }

    private fun launchGame(packageName: String) {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent != null) {
            startActivity(launchIntent)
        }
    }
}
