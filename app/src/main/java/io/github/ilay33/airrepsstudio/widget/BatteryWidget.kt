package io.github.ilay33.airrepsstudio.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Typeface
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.ilay33.airrepsstudio.MainActivity
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.protocol.Level

/**
 * Second home screen widget: buds and case artwork over L / R / Case battery rings,
 * like the battery overview in the app. Same saved state as the EQ widget.
 */
class BatteryWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val flow = WidgetState.flow(context)
        provideContent {
            val state by flow.collectAsState()
            BatteryContent(state)
        }
    }

    /** Shown in the widget picker (Android 15+). */
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val sample = WidgetSnapshot(
            connected = true,
            left = Level(100, true), right = Level(100, true), case = Level(88, false),
        )
        provideContent { BatteryContent(sample) }
    }
}

class BatteryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BatteryWidget()
}

@Composable
private fun BatteryContent(state: WidgetSnapshot) {
    val context = LocalContext.current
    val size = LocalSize.current
    val density = context.resources.displayMetrics.density
    // Whole content as one bitmap: an RTL launcher mirrors Glance/RemoteViews rows, so row
    // order cannot be trusted. A bitmap cannot be mirrored; direction follows the app's
    // chosen language (Hebrew = RTL like the app, English = LTR), not launcher/system.
    val rtl = appIsRtl(context)
    val bitmap = remember(state, size, rtl) {
        batteryBitmap(context, state, rtl, (size.width.value * density).toInt(), (size.height.value * density).toInt(), density)
    }
    // Solid colour Box under the glass drawable: some launchers (MIUI) drop a drawable-only
    // Glance background, leaving the widget transparent over the wallpaper.
    Box(
        GlanceModifier.fillMaxSize().cornerRadius(20.dp).background(BatteryWidgetColors.background)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Image(
            ImageProvider(bitmap), contentDescription = "L R Case battery",
            contentScale = ContentScale.FillBounds,
            modifier = GlanceModifier.fillMaxSize().cornerRadius(20.dp).background(R.drawable.bg_widget_glass),
        )
    }
}

private fun batteryBitmap(context: Context, state: WidgetSnapshot, rtl: Boolean, w: Int, h: Int, d: Float): Bitmap {
    val width = w.coerceAtLeast(1); val height = h.coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val pad = 12f * d
    val contentW = width - 2 * pad
    val ring = minOf(46f * d, height * 0.30f)
    val percentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (state.connected) 0xFFD8DEDF.toInt() else 0xFFAEB6B7.toInt()
        textSize = 14f * d; textAlign = Paint.Align.CENTER
    }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF7F7F7.toInt(); textSize = 12f * d; textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    val textH = percentPaint.textSize + labelPaint.textSize + 8f * d
    val artworkH = (height - 2 * pad - ring - textH - 8f * d).coerceAtLeast(10f * d)
    // Returns the rect actually drawn, so each ring can sit under its own artwork.
    // Artwork is a little smaller than the space allows and bottom-aligned, so the
    // rings stay close under it instead of the art filling the whole widget.
    fun artwork(res: Int, left: Float, boxW: Float): RectF {
        val src = BitmapFactory.decodeResource(context.resources, res)
            ?: return RectF(left, pad, left + boxW, pad + artworkH)
        val scale = minOf(boxW / src.width, artworkH * 0.9f / src.height)
        val dw = src.width * scale; val dh = src.height * scale
        val x = left + (boxW - dw) / 2f; val y = pad + artworkH - dh
        val rect = RectF(x, y, x + dw, y + dh)
        canvas.drawBitmap(src, null, rect, Paint(Paint.ANTI_ALIAS_FLAG))
        return rect
    }
    // App-language order, like the app: LTR buds left / L, R, Case; RTL mirrored.
    val budsRect: RectF
    val caseRect: RectF
    if (rtl) {
        caseRect = artwork(R.drawable.airpro_case, pad, contentW / 2f - 8f * d)
        budsRect = artwork(R.drawable.airpro_buds, pad + contentW / 2f + 8f * d, contentW / 2f - 8f * d)
    } else {
        budsRect = artwork(R.drawable.airpro_buds, pad, contentW / 2f - 8f * d)
        caseRect = artwork(R.drawable.airpro_case, pad + contentW / 2f + 8f * d, contentW / 2f - 8f * d)
    }
    // Bud centres inside airpro_buds.png (920px wide): left bud spans x 29..423,
    // right bud 495..889, so their centres are at 226/920 and 692/920 of the drawn
    // width. Rings go under those exact points (and under the case centre), not in
    // equal thirds — thirds put R and Case away from the artwork above them.
    val firstBudCx = budsRect.left + budsRect.width() * 226f / 920f
    val secondBudCx = budsRect.left + budsRect.width() * 692f / 920f
    val caseCx = caseRect.centerX()
    // RTL mirrors the order like the app: L under the right-hand bud, R under the left.
    val cells = if (rtl) listOf(
        Triple(state.case, "Case", caseCx),
        Triple(state.right, "R", firstBudCx),
        Triple(state.left, "L", secondBudCx),
    ) else listOf(
        Triple(state.left, "L", firstBudCx),
        Triple(state.right, "R", secondBudCx),
        Triple(state.case, "Case", caseCx),
    )
    val ringTop = pad + artworkH + 8f * d
    cells.forEach { (level, label, cx) ->
        canvas.drawBitmap(ringBitmap(level), null, RectF(cx - ring / 2f, ringTop, cx + ring / 2f, ringTop + ring), Paint(Paint.ANTI_ALIAS_FLAG))
        val percent = level?.percent?.takeIf { it in 0..100 }
        canvas.drawText(if (percent != null) "$percent%" else "–", cx, ringTop + ring + percentPaint.textSize + 3f * d, percentPaint)
        canvas.drawText(label, cx, ringTop + ring + percentPaint.textSize + labelPaint.textSize + 6f * d, labelPaint)
    }
    return bitmap
}

@Composable
private fun BatteryCell(level: Level?, label: String, connected: Boolean, ringSize: androidx.compose.ui.unit.Dp, modifier: GlanceModifier) {
    val ring = remember(level) { ringBitmap(level) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(ImageProvider(ring), contentDescription = null, modifier = GlanceModifier.size(ringSize))
        Spacer(GlanceModifier.height(3.dp))
        Text(
            level?.takeIf { it.percent in 0..100 }?.let { "${it.percent}%" } ?: "–",
            maxLines = 1,
            style = TextStyle(
                color = if (connected) BatteryWidgetColors.secondaryText else BatteryWidgetColors.dimText,
                fontSize = 14.sp, textAlign = TextAlign.Center,
            ),
        )
        Text(
            label, maxLines = 1,
            style = TextStyle(
                color = BatteryWidgetColors.primaryText, fontSize = 12.sp,
                fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
            ),
        )
    }
}

private object BatteryWidgetColors {
    val background = ColorProvider(Color(0xFF161E21))
    val primaryText = ColorProvider(Color(0xFFF7F7F7))
    val secondaryText = ColorProvider(Color(0xFFD8DEDF))
    val dimText = ColorProvider(Color(0xFFAEB6B7))
}

/** Green battery ring with a charging bolt in the middle, like the app's battery overview. */
private fun ringBitmap(level: Level?): Bitmap {
    val px = 192
    val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val stroke = px * 0.07f
    val inset = stroke / 2f + 2f
    val oval = RectF(inset, inset, px - inset, px - inset)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND
    }
    paint.color = 0xFF3A4448.toInt()
    canvas.drawArc(oval, 0f, 360f, false, paint)
    val percent = level?.percent?.takeIf { it in 0..100 }
    if (percent != null && percent > 0) {
        // StudioDesign.good, the app's battery ring colour.
        paint.color = 0xFF29A86B.toInt()
        canvas.drawArc(oval, -90f, 360f * percent / 100f, false, paint)
    }
    if (level?.charging == true) {
        // Same bolt as the app (Material Icons.Rounded.Bolt, 20dp in a 46dp ring,
        // tinted StudioDesign.good) — outline points from its 24x24 viewport,
        // also in res/drawable/ic_bolt_rounded.xml. Not the yellow ⚡ emoji.
        val box = px * 20f / 46f
        val s = box / 24f
        val ox = px / 2f - 12f * s; val oy = px / 2f - 12f * s
        val points = listOf(
            11f to 21f, 10f to 21f, 11f to 14f, 7.5f to 14f, 7.12f to 13.34f,
            7.19f to 13.22f, 13f to 3f, 14f to 3f, 13f to 10f, 16.5f to 10f,
            16.97f to 10.51f, 16.9f to 10.66f,
        )
        val bolt = Path().apply {
            points.forEachIndexed { i, (x, y) ->
                if (i == 0) moveTo(ox + x * s, oy + y * s) else lineTo(ox + x * s, oy + y * s)
            }
            close()
        }
        val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF29A86B.toInt() }
        canvas.drawPath(bolt, boltPaint)
        // Round stroke over the outline for the Rounded variant's soft corners.
        boltPaint.apply {
            style = Paint.Style.STROKE; strokeWidth = box * 0.045f
            strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
        }
        canvas.drawPath(bolt, boltPaint)
    }
    return bitmap
}
