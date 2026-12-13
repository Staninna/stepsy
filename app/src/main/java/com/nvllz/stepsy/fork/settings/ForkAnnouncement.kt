@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.nvllz.stepsy.fork.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.Spanned
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.URLSpan
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat
import androidx.fragment.app.FragmentActivity
import com.nvllz.stepsy.R
import com.nvllz.stepsy.ui.announcement.Announcement
import com.nvllz.stepsy.ui.announcement.AnnouncementContent
import com.nvllz.stepsy.ui.announcement.GITHUB_URL
import com.nvllz.stepsy.ui.announcement.Kind
import kotlinx.coroutines.launch

/** Upstream's announcement and star prompt sheet, restyled. Hooked from MainActivity. */
@Composable
fun ForkAnnouncementSheet(kind: Kind, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val announcement = AnnouncementContent.current
    var locked by remember { mutableStateOf(kind == Kind.ANNOUNCEMENT && announcement?.swipeDismiss == false) }
    val state = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { value -> !locked || value != SheetValue.Hidden },
    )

    fun close() {
        locked = false
        scope.launch { state.hide() }.invokeOnCompletion { onDismiss() }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!locked) onDismiss() },
        sheetState = state,
        sheetGesturesEnabled = !locked,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        BackHandler(enabled = locked) { }
        AnnouncementContentView(
            kind = kind,
            announcement = announcement,
            onTranslate = { a ->
                val plain = if (a.bodyIsHtml) HtmlCompat.fromHtml(a.body, HtmlCompat.FROM_HTML_MODE_LEGACY).toString() else a.body
                openUrl(
                    ctx,
                    Uri.parse("https://translate.google.com/").buildUpon()
                        .appendQueryParameter("sl", "auto")
                        .appendQueryParameter("text", "${a.title}\n\n$plain")
                        .build().toString(),
                )
            },
            onAction = (ctx as? FragmentActivity)?.let { act ->
                announcement?.onAction?.let { action -> { action(act); close() } }
            },
            onStar = {
                openUrl(ctx, GITHUB_URL)
                close()
            },
            onClose = ::close,
            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
        )
    }
}

@Composable
internal fun AnnouncementContentView(
    kind: Kind,
    announcement: Announcement?,
    onTranslate: (Announcement) -> Unit,
    onAction: (() -> Unit)?,
    onStar: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
    ) {
        Box(
            Modifier.size(88.dp).clip(MaterialShapes.SoftBurst.toShape()).background(
                if (kind == Kind.STAR) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
            ),
            contentAlignment = Alignment.Center,
        ) {
            val emoji = announcement?.badge?.ifBlank { null }
            when {
                kind == Kind.STAR -> Icon(
                    painterResource(R.drawable.ic_github), null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(44.dp),
                )
                emoji != null -> Text(emoji, fontSize = 40.sp)
                else -> Icon(
                    painterResource(R.drawable.ic_notification), null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(40.dp),
                )
            }
        }
        when (kind) {
            Kind.ANNOUNCEMENT -> if (announcement != null) {
                Text(announcement.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 20.dp))
                Text(
                    if (announcement.bodyIsHtml) announcement.body.asRichText(MaterialTheme.colorScheme.primary) else AnnotatedString(announcement.body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
                TextButton(onClick = { onTranslate(announcement) }, modifier = Modifier.padding(top = 4.dp)) {
                    Icon(painterResource(R.drawable.ic_language), null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(R.string.translate))
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (announcement.actionLabel != null && onAction != null) {
                        FilledTonalButton(onClick = onClose, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                            Text(stringResource(R.string.announcement_dismiss))
                        }
                        Button(onClick = onAction, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                            Text(announcement.actionLabel)
                        }
                    } else {
                        Button(onClick = onClose, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                            Text(stringResource(R.string.announcement_dismiss))
                        }
                    }
                }
            }
            Kind.STAR -> {
                Text(stringResource(R.string.star_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 20.dp))
                Text(
                    stringResource(R.string.star_body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Button(onClick = onStar, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().padding(top = 24.dp).heightIn(min = 56.dp)) {
                    Icon(painterResource(R.drawable.ic_star), null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(R.string.star_button))
                }
                TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.star_dismiss))
                }
            }
        }
    }
}

private fun String.asRichText(linkColor: Color): AnnotatedString {
    val spanned = HtmlCompat.fromHtml(this, HtmlCompat.FROM_HTML_MODE_LEGACY) as Spanned
    return buildAnnotatedString {
        append(spanned.toString())
        spanned.getSpans(0, spanned.length, Any::class.java).forEach { span ->
            val start = spanned.getSpanStart(span)
            val end = spanned.getSpanEnd(span)
            if (start >= end) return@forEach
            when (span) {
                is URLSpan -> addLink(
                    LinkAnnotation.Url(
                        span.url,
                        TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
                    ),
                    start, end,
                )
                is StyleSpan -> when (span.style) {
                    android.graphics.Typeface.BOLD -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, end)
                    android.graphics.Typeface.ITALIC -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, end)
                    android.graphics.Typeface.BOLD_ITALIC ->
                        addStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic), start, end)
                }
                is TypefaceSpan -> if (span.family?.endsWith("monospace") == true) {
                    addStyle(SpanStyle(fontFamily = FontFamily.Monospace), start, end)
                }
            }
        }
    }
}

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: ActivityNotFoundException) {
    }
}
