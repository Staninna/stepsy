@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.nvllz.stepsy.fork

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.Group
import com.nvllz.stepsy.fork.common.ListRow
import com.nvllz.stepsy.fork.common.SectionTitle
import com.nvllz.stepsy.fork.common.ShapeBadge
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class ThemeScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun sample() = @androidx.compose.runtime.Composable {
        Column(Modifier.fillMaxSize().padding(top = 24.dp)) {
            Text("12,481", style = MaterialTheme.typography.displayLarge, modifier = Modifier.padding(horizontal = 20.dp))
            Row(Modifier.padding(20.dp)) {
                ShapeBadge(R.drawable.ic_distance, polygon = MaterialShapes.Cookie9Sided)
                Spacer(Modifier.width(12.dp))
                ShapeBadge(R.drawable.ic_calories, polygon = MaterialShapes.Clover4Leaf,
                    container = MaterialTheme.colorScheme.tertiaryContainer, content = MaterialTheme.colorScheme.onTertiaryContainer)
                Spacer(Modifier.width(12.dp))
                ShapeBadge(R.drawable.ic_target, polygon = MaterialShapes.Sunny,
                    container = MaterialTheme.colorScheme.secondaryContainer, content = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            SectionTitle("General")
            Group {
                item { ListRow("Unit system", summary = "Metric", icon = R.drawable.ic_unit) }
                item { ListRow("Hourly breakdown", summary = "Show steps per hour", icon = R.drawable.ic_clock) { Switch(true, {}) } }
                item { ListRow("Day starts at", summary = "00:00", icon = R.drawable.ic_clock_breakdown) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    @Test fun themeLight() = compose.snap("theme", dark = false, content = sample())
    @Test fun themeDark() = compose.snap("theme", dark = true, content = sample())
}
