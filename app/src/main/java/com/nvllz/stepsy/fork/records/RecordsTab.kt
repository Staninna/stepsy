package com.nvllz.stepsy.fork.records

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.theme.ForkTheme
import com.nvllz.stepsy.fork.trends.StatsScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The Records tab of the fork's home (replaces upstream's Achievements screen, without badges).
 * Loads its own data from the app context. [contentPadding] carries the insets and the bottom
 * toolbar height.
 */
@Composable
fun RecordsTab(modifier: Modifier = Modifier, contentPadding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues()) {
    val app = LocalContext.current.applicationContext
    var refresh by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<RecordsState?>(null) }
    LaunchedEffect(refresh) {
        state = runCatching { withContext(Dispatchers.IO) { RecordsLoader.load(app) } }.getOrElse { state }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        var paused = false
        val observer = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_PAUSE) paused = true
            if (e == Lifecycle.Event.ON_RESUME && paused) { paused = false; refresh++ }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    RecordsScreen(state, modifier, contentPadding)
}

/**
 * Hook target for [com.nvllz.stepsy.ui.AchievementsActivity]: shows Records instead of upstream's
 * Achievements. Always returns true so the hook can return right after.
 */
fun showRecordsScreen(activity: ComponentActivity): Boolean {
    activity.setContent {
        ForkTheme {
            StatsScaffold(stringResource(R.string.personal_records), onBack = { activity.onBackPressedDispatcher.onBackPressed() }) { padding ->
                RecordsTab(contentPadding = padding)
            }
        }
    }
    return true
}

/** The fork drops milestone badges, so [com.nvllz.stepsy.service.MotionService] posts no milestone notifications. */
fun milestoneNotificationsEnabled(): Boolean = false
