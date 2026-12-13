package com.nvllz.stepsy.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.nvllz.stepsy.ui.theme.StepsyTheme
import com.nvllz.stepsy.util.AppPreferences
import com.nvllz.stepsy.util.Util

class DailyGoalsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        Util.applyTheme(AppPreferences.theme)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            com.nvllz.stepsy.fork.theme.ForkTheme { // fork: Material 3 Expressive theme
                com.nvllz.stepsy.fork.settings.ForkDailyGoalsScreen(onBack = { onBackPressedDispatcher.onBackPressed() }) // fork: Expressive daily goal screen
            }
        }
    }
}
