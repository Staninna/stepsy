@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.nvllz.stepsy.fork.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nvllz.stepsy.BuildConfig
import com.nvllz.stepsy.R
import com.nvllz.stepsy.fork.common.Group
import com.nvllz.stepsy.fork.common.SectionTitle

internal const val URL_UPSTREAM = "https://github.com/nvllz/stepsy"
/** This fork's own notes. The original's releases can't be installed over it. */
private const val URL_RELEASES = "https://github.com/Staninna/stepsy/releases"
private const val URL_ISSUES = "$URL_UPSTREAM/issues"
private const val URL_AUTHOR = "https://github.com/nvllz"
private const val URL_ORIGINAL = "https://github.com/0xf4b1/motionmate"
private const val URL_LICENSE = "https://www.gnu.org/licenses/gpl-3.0.html"

/** About page. Hooked from AboutActivity. */
@Composable
fun ForkAboutScreen(onBack: () -> Unit) {
    val uri = LocalUriHandler.current
    AboutContent(BuildConfig.VERSION_NAME, onBack) { url -> runCatching { uri.openUri(url) } }
}

@Composable
internal fun AboutContent(versionName: String, onBack: () -> Unit, open: (String) -> Unit) {
    val ctx = LocalContext.current
    val s: (Int) -> String = ctx::getString
    ForkPage(stringResource(R.string.about_stepsy), onBack) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
            Box(
                Modifier.size(112.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_launcher_mono_foreground),
                    null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.requiredSize(132.dp),
                )
            }
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 20.dp))
            Text(
                stringResource(R.string.fork_about_tagline),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            FilledTonalButton(
                onClick = { open(URL_RELEASES) },
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.padding(top = 16.dp).heightIn(min = 48.dp),
            ) {
                Text("${stringResource(R.string.about_version)} $versionName")
            }
        }

        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
        ) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(40.dp).clip(MaterialShapes.Clover4Leaf.toShape()).background(MaterialTheme.colorScheme.tertiary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(R.drawable.ic_about_code), null, tint = MaterialTheme.colorScheme.onTertiary, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(16.dp))
                    Text(stringResource(R.string.fork_about_fork_title), style = MaterialTheme.typography.titleLarge)
                }
                Text(
                    stringResource(R.string.fork_about_fork_body),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
                OutlinedButton(
                    onClick = { open(URL_UPSTREAM) },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.padding(top = 16.dp).heightIn(min = 48.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_github), null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(R.string.fork_about_fork_link))
                }
            }
        }

        SectionTitle(s(R.string.fork_about_original))
        Group {
            link(s(R.string.about_source_code), s(R.string.about_source_code_summary), R.drawable.ic_about_code) { open(URL_UPSTREAM) }
            link(s(R.string.about_report_bug), icon = R.drawable.ic_about_bug) { open(URL_ISSUES) }
            link(s(R.string.about_author), "nvllz", R.drawable.ic_about_author) { open(URL_AUTHOR) }
            link(s(R.string.about_original_creator), s(R.string.about_original_creator_summary), R.drawable.ic_bulb) { open(URL_ORIGINAL) }
        }
        Spacer(Modifier.padding(top = 8.dp))
        Group {
            link(s(R.string.about_license), s(R.string.about_license_summary), R.drawable.ic_about_license) { open(URL_LICENSE) }
        }
    }
}
