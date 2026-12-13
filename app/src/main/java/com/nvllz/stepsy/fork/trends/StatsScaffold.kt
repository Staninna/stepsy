@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.nvllz.stepsy.fork.trends

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.theme.ForkTheme
import com.nvllz.stepsy.util.ReportKind

/** A stats tab as a screen of its own: collapsing top app bar with a back button. */
@Composable
fun StatsScaffold(title: String, onBack: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painterResource(R.drawable.ic_fork_stats_back),
                            stringResource(androidx.appcompat.R.string.abc_action_bar_up_description),
                        )
                    }
                },
                scrollBehavior = scroll,
            )
        },
        content = content,
    )
}

/**
 * Hook target for [com.nvllz.stepsy.ui.ReportsActivity]: shows Trends instead of upstream's
 * Reports. [bootRange] is the kind, start and end the activity parsed from its intent. Always
 * returns true so the hook can return right after.
 */
fun showTrendsScreen(activity: ComponentActivity, bootRange: Triple<ReportKind, String?, String?>?): Boolean {
    activity.setContent {
        ForkTheme {
            StatsScaffold(stringResource(R.string.fork_trends_title), onBack = { activity.onBackPressedDispatcher.onBackPressed() }) { padding ->
                TrendsRoute(Modifier, padding, bootRange)
            }
        }
    }
    return true
}
