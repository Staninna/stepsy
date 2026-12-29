package com.nvllz.stepsy.fork.widget

import android.util.TypedValue
import android.view.View
import android.widget.TextView
import com.nvllz.stepsy.R
import com.nvllz.stepsy.ui.widgetconfig.WidgetConfigType
import com.nvllz.stepsy.ui.widgetconfig.WidgetConfigValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.xmlpull.v1.XmlPullParser

/** The look the widgets share with Clock and Trekk: number and label in the same shades and sizes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class WidgetLookTest {
    private val wallpaper = WidgetConfigValues(useDynamicColors = true)

    private fun View.text(id: Int): TextView = findViewById(id)
    private fun TextView.sp() = textSize / TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 1f, resources.displayMetrics)

    @Test fun everyWidgetHasTheSharedNumberAndLabel() {
        for (dark in listOf(false, true)) {
            val context = WidgetRender.context(dark)
            val number = context.getColor(if (dark) android.R.color.system_accent1_100 else android.R.color.system_accent1_600)
            val label = context.getColor(if (dark) android.R.color.system_accent2_100 else android.R.color.system_accent2_600)
            for (type in WidgetConfigType.entries) {
                val widget = WidgetRender.widget(context, type, wallpaper)
                assertEquals("$type number", number, widget.text(R.id.fork_widget_steps).currentTextColor)
                assertEquals("$type label", label, widget.text(R.id.fork_widget_detail).currentTextColor)
                assertEquals("$type number", 28f, widget.text(R.id.fork_widget_steps).sp(), 0.1f)
                assertEquals("$type label", 13f, widget.text(R.id.fork_widget_detail).sp(), 0.1f)
            }
        }
    }

    @Test fun aSmallWidgetGetsASmallerNumber() {
        val context = WidgetRender.context(false)
        fun size(type: WidgetConfigType, width: Float) =
            WidgetRender.widget(context, type, wallpaper, WidgetRender.sample(context, steps = 12_345), ForkWidgetSize(width, 96f)).text(R.id.fork_widget_steps).sp()
        assertTrue(size(WidgetConfigType.COMPACT, 60f) < 24f)
        assertTrue(size(WidgetConfigType.ICON, 150f) < 24f)
        assertTrue(size(WidgetConfigType.PLAIN, 120f) < 28f)
    }

    @Test fun stepsyGreenKeepsItsCompactTile() {
        val context = WidgetRender.context(false)
        val widget = WidgetRender.widget(context, WidgetConfigType.COMPACT, WidgetConfigValues())
        assertEquals(context.getColor(R.color.fork_widget_fixed_on_primary_container), widget.text(R.id.fork_widget_steps).currentTextColor)
    }

    @Test fun plainSplitsTheNumberFromTheWord() {
        val widget = WidgetRender.widget(WidgetRender.context(false), WidgetConfigType.PLAIN, wallpaper)
        assertEquals("8432", widget.text(R.id.fork_widget_steps).text.toString())
        assertEquals("steps", widget.text(R.id.fork_widget_detail).text.toString())
    }

    /** Upstream has a second set of these files for Android 9 and later, the one every phone reads now. */
    @Test fun thePickerShowsTheForkDesign() {
        val context = WidgetRender.context(false)
        for (info in listOf(R.xml.widget_icon_info, R.xml.widget_compact_info, R.xml.widget_plain_info, R.xml.widget_ring_info)) {
            val xml = context.resources.getXml(info)
            while (xml.next() != XmlPullParser.START_TAG) Unit
            for (attribute in listOf("initialLayout", "initialKeyguardLayout", "previewLayout")) {
                val layout = xml.getAttributeResourceValue("http://schemas.android.com/apk/res/android", attribute, 0)
                val name = context.resources.getResourceEntryName(layout)
                assertTrue("$attribute is $name", name.startsWith("fork_widget_"))
            }
        }
    }
}
