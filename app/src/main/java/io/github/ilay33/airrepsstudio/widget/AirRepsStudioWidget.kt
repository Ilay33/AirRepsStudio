package io.github.ilay33.airrepsstudio.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Typeface
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import androidx.core.net.toUri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.unit.ColorProvider
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.layout.ContentScale
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.action.actionStartService
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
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
import androidx.glance.text.TextStyle
import androidx.compose.ui.graphics.Color
import io.github.ilay33.airrepsstudio.MainActivity
import io.github.ilay33.airrepsstudio.R

/**
 * Home screen widget: battery and the playing EQ with its curve. Small: arrows step through the user's own EQs.
 * Wide: a button for each of up to four of them. Mirror of the iOS home screen widget.
 */
class AirRepsStudioWidget : GlanceAppWidget() {
    // Exact: the widget knows its real size, so the curve is drawn pixel for pixel (Responsive only reports the
    // nearest of two buckets, and the stretched bitmap went blurry and was cut off on short widgets).
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val flow = WidgetState.flow(context)
        provideContent {
            // Read in the composition: a running widget session recomposes when the app saves a new state.
            val state by flow.collectAsState()
            Content(state)
        }
    }

    /** Shown in the widget picker (Android 15+). */
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val sample = WidgetSnapshot(
            items = listOf("a" to "Podcast", "b" to "Bass-Boost"), activeID = "a", activeName = "Podcast",
            curve = WidgetSnapshot.frequencies.map { f -> (3 * kotlin.math.exp(-kotlin.math.ln(f / 2500).let { it * it } / 0.8) + 1).toFloat() },
            connected = true, left = io.github.ilay33.airrepsstudio.race.protocol.Level(82, false),
            right = io.github.ilay33.airrepsstudio.race.protocol.Level(85, false), case = io.github.ilay33.airrepsstudio.race.protocol.Level(60, false),
        )
        provideContent { Content(sample) }
    }

    companion object {
        val SMALL = DpSize(120.dp, 120.dp)
        val WIDE = DpSize(250.dp, 120.dp)
    }
}

class AirRepsStudioWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AirRepsStudioWidget()
}

@Composable
private fun Content(state: WidgetSnapshot) {
    val context = LocalContext.current
    // Without the Bluetooth permission every tap opens the app, which asks for it.
    val canAct = BudsActionService.hasBluetoothPermission(context)
    val size = LocalSize.current
    val wide = size.width >= AirRepsStudioWidget.WIDE.width
    val arrows = !wide && state.items.size > 1
    // Short widgets: the arrows sit left and right of the curve instead of below it, so the curve keeps its room.
    val compact = size.height < 160.dp
    val chips = wide && state.items.isNotEmpty()
    // The room the curve gets (widget minus padding, header, name, arrows, chip column), drawn at exactly that size.
    val curveW = (size.width - 24.dp - (if (chips) 122.dp else 0.dp) - (if (arrows && compact) 84.dp else 0.dp)).coerceAtLeast(40.dp)
    // Battery line may wrap to two lines on narrow widgets, so reserve room for the second line.
    val curveH = (size.height - 24.dp - 18.dp - 4.dp - 28.dp - 5.dp - 24.dp - 12.dp -
        (if (arrows && !compact) 36.dp else 0.dp)).coerceIn(14.dp, 120.dp)
    val density = context.resources.displayMetrics.density
    val curve = remember(state.curve, curveW, curveH) {
        curveBitmap(state.curve, (curveW.value * density).toInt(), (curveH.value * density).toInt(), density)
    }
    // Solid colour Box under the glass drawable: some launchers (MIUI) drop a drawable-only
    // Glance background, leaving the widget transparent over the wallpaper.
    Box(GlanceModifier.fillMaxSize().cornerRadius(20.dp).background(WidgetColors.background)) {
    Row(
        GlanceModifier.fillMaxSize().cornerRadius(20.dp).background(R.drawable.bg_widget_glass)
            .padding(12.dp).clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(GlanceModifier.defaultWeight().fillMaxHeight()) {
            // Header, battery line and EQ name as bitmaps: launcher mirroring must not flip
            // them; direction follows the app's chosen language, not launcher/system.
            val columnW = (size.width - 24.dp - (if (chips) 122.dp else 0.dp)).coerceAtLeast(40.dp)
            Header(columnW)
            Spacer(GlanceModifier.height(4.dp))
            BatterySummary(state, columnW)
            Spacer(GlanceModifier.height(5.dp))
            EqName(state.activeName ?: context.getString(if (state.items.isEmpty()) R.string.widget_no_eqs else R.string.widget_no_eq), columnW)
            val image = @Composable { modifier: GlanceModifier ->
                Image(
                    ImageProvider(curve), contentDescription = null,
                    colorFilter = ColorFilter.tint(WidgetColors.teal),
                    contentScale = ContentScale.Fit,
                    modifier = modifier,
                )
            }
            if (arrows && compact) {
                Row(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                    ArrowButton(R.drawable.ic_chevron_left, R.string.widget_previous, step(context, -1, canAct))
                    image(GlanceModifier.defaultWeight().fillMaxHeight().padding(horizontal = 6.dp, vertical = 6.dp))
                    ArrowButton(R.drawable.ic_chevron_right, R.string.widget_next, step(context, 1, canAct))
                }
            } else {
                image(GlanceModifier.fillMaxWidth().defaultWeight().padding(vertical = 6.dp))
                if (arrows) Arrows(state, canAct)
            }
        }
        if (chips) {
            Spacer(GlanceModifier.width(12.dp))
            Column(GlanceModifier.width(110.dp).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                for ((i, item) in window(state).withIndex()) {
                    if (i > 0) Spacer(GlanceModifier.height(4.dp))
                    Chip(item.second, active = item.first == state.activeID,
                        action = if (!canAct) actionStartActivity<MainActivity>()
                        else service(context, BudsActionService.ACTION_EQ_SELECT, item.first) {
                            putExtra(BudsActionService.EXTRA_ID, item.first)
                        })
                }
            }
        }
    }
    }
}

@Composable
private fun Header(width: androidx.compose.ui.unit.Dp) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val rtl = appIsRtl(context)
    val bitmap = remember(width, rtl) { headerBitmap(context, rtl, (width.value * density).toInt(), density) }
    Image(ImageProvider(bitmap), contentDescription = "AirReps Studio",
        modifier = GlanceModifier.width(width).height(18.dp))
}

private fun headerBitmap(context: Context, rtl: Boolean, w: Int, d: Float): Bitmap {
    val width = w.coerceAtLeast(1); val height = (18f * d).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF7F7F7.toInt(); textSize = 12f * d
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    val title = "AirReps Studio"
    val icon = 18f * d; val gap = 6f * d
    val textW = paint.measureText(title)
    val baseline = height / 2f - (paint.descent() + paint.ascent()) / 2f
    // Official Studio icon, untinted; start side follows the app language.
    val iconX = if (rtl) width - icon else 0f
    BitmapFactory.decodeResource(context.resources, R.drawable.studio_icon)?.let {
        canvas.drawBitmap(it, null, android.graphics.RectF(iconX, 0f, iconX + icon, icon), Paint(Paint.ANTI_ALIAS_FLAG))
    }
    canvas.drawText(title, if (rtl) width - icon - gap - textW else icon + gap, baseline, paint)
    return bitmap
}

@Composable
private fun EqName(name: String, width: androidx.compose.ui.unit.Dp) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val rtl = appIsRtl(context)
    val bitmap = remember(name, width, rtl) { eqNameBitmap(name, rtl, (width.value * density).toInt(), density) }
    Image(ImageProvider(bitmap), contentDescription = name,
        modifier = GlanceModifier.width(width).height(20.dp))
}

private fun eqNameBitmap(name: String, rtl: Boolean, w: Int, d: Float): Bitmap {
    val width = w.coerceAtLeast(1); val height = (20f * d).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF7F7F7.toInt(); textSize = 15f * d; typeface = Typeface.DEFAULT_BOLD
    }
    var text = name
    while (text.length > 1 && paint.measureText(text) > width) text = text.dropLast(1)
    if (text != name) text = text.dropLast(1) + "…"
    val baseline = height / 2f - (paint.descent() + paint.ascent()) / 2f
    canvas.drawText(text, if (rtl) width - paint.measureText(text) else 0f, baseline, paint)
    return bitmap
}

@Composable
private fun BatterySummary(state: WidgetSnapshot, width: androidx.compose.ui.unit.Dp) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val rtl = appIsRtl(context)
    val bitmap = remember(state, width, rtl) {
        batterySummaryBitmap(context, state, rtl, (width.value * density).toInt(), density)
    }
    Image(ImageProvider(bitmap), contentDescription = "L R Case battery",
        modifier = GlanceModifier.width(width).height(16.dp))
}

private fun batterySummaryBitmap(context: Context, state: WidgetSnapshot, rtl: Boolean, w: Int, d: Float): Bitmap {
    val width = w.coerceAtLeast(1); val height = (16f * d).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    // App-language order like the app: LTR L · R · Case, RTL mirrored. Bolt is the app's
    // Material Rounded Bolt in StudioDesign.good green (ic_bolt_rounded), not ⚡ emoji.
    val cells = if (rtl) listOf("Case" to state.case, "R" to state.right, "L" to state.left)
        else listOf("L" to state.left, "R" to state.right, "Case" to state.case)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (state.connected) 0xFFD8DEDF.toInt() else 0xFFAEB6B7.toInt()
        textSize = 11f * d
    }
    val bolt = androidx.core.content.ContextCompat.getDrawable(context, R.drawable.ic_bolt_rounded)
    fun segmentWidth(label: String, level: io.github.ilay33.airrepsstudio.race.protocol.Level?): Float {
        val percent = level?.percent?.takeIf { it in 0..100 }
        val text = if (percent != null) "$label $percent%" else "$label –"
        return paint.measureText(text) + if (percent != null && level?.charging == true) 12f * d else 0f
    }
    val separator = " · "
    var total = cells.sumOf { segmentWidth(it.first, it.second).toDouble() }.toFloat() +
        paint.measureText(separator) * (cells.size - 1)
    if (total > width) { // shrink to fit instead of clipping Case
        paint.textSize *= width / total
        total = cells.sumOf { segmentWidth(it.first, it.second).toDouble() }.toFloat() +
            paint.measureText(separator) * (cells.size - 1)
    }
    var x = if (rtl) width - total else 0f
    val baseline = height / 2f - (paint.descent() + paint.ascent()) / 2f
    cells.forEachIndexed { index, (label, level) ->
        if (index > 0) { canvas.drawText(separator, x, baseline, paint); x += paint.measureText(separator) }
        val percent = level?.percent?.takeIf { it in 0..100 }
        val text = if (percent != null) "$label $percent%" else "$label –"
        canvas.drawText(text, x, baseline, paint); x += paint.measureText(text)
        if (percent != null && level?.charging == true && bolt != null) {
            val s = (12f * d).toInt()
            bolt.setBounds(x.toInt(), (height - s) / 2, x.toInt() + s, (height + s) / 2)
            bolt.draw(canvas)
            x += s
        }
    }
    return bitmap
}

@Composable
private fun Arrows(state: WidgetSnapshot, canAct: Boolean) {
    val context = LocalContext.current
    fun step(offset: Int) = step(context, offset, canAct)
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        ArrowButton(R.drawable.ic_chevron_left, R.string.widget_previous, step(-1))
        Spacer(GlanceModifier.defaultWeight())
        val index = state.items.indexOfFirst { it.first == state.activeID }
        Text(if (index >= 0) "${index + 1}/${state.items.size}" else "–/${state.items.size}",
            style = TextStyle(color = WidgetColors.secondaryText, fontSize = 12.sp))
        Spacer(GlanceModifier.defaultWeight())
        ArrowButton(R.drawable.ic_chevron_right, R.string.widget_next, step(1))
    }
}

@Composable
private fun ArrowButton(icon: Int, description: Int, action: Action) {
    Box(
        GlanceModifier.size(36.dp).cornerRadius(18.dp).background(WidgetColors.softSurface).clickable(action),
        contentAlignment = Alignment.Center,
    ) {
        Image(ImageProvider(icon), contentDescription = LocalContext.current.getString(description),
            colorFilter = ColorFilter.tint(WidgetColors.primaryText), modifier = GlanceModifier.size(20.dp))
    }
}

@Composable
private fun Chip(name: String, active: Boolean, action: Action) {
    Box(
        GlanceModifier.fillMaxWidth().height(28.dp).cornerRadius(14.dp)
            .background(if (active) WidgetColors.teal else WidgetColors.softSurface)
            .clickable(action).padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(name, maxLines = 1, style = TextStyle(
            color = if (active) WidgetColors.primaryText else WidgetColors.secondaryText,
            fontSize = 12.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium))
    }
}

private object WidgetColors {
    val background = ColorProvider(Color(0xFF161E21))
    val teal = ColorProvider(Color(0xFF39B8C8))
    val primaryText = ColorProvider(Color(0xFFF7F7F7))
    val secondaryText = ColorProvider(Color(0xFFD8DEDF))
    val dimText = ColorProvider(Color(0xFFAEB6B7))
    val softSurface = ColorProvider(Color(0xFF303638))
}

/** Step through the user's EQs (or open the app without the Bluetooth permission). */
private fun step(context: Context, offset: Int, canAct: Boolean): Action = if (!canAct) actionStartActivity<MainActivity>()
else service(context, BudsActionService.ACTION_EQ_STEP, "$offset") { putExtra(BudsActionService.EXTRA_OFFSET, offset) }

/** Up to four of the user's EQs, a window that contains the playing one. */
private fun window(state: WidgetSnapshot): List<Pair<String, String>> {
    val all = state.items
    if (all.size <= 4) return all
    val i = all.indexOfFirst { it.first == state.activeID }.coerceAtLeast(0)
    val from = (i - 1).coerceIn(0, all.size - 4)
    return all.subList(from, from + 4)
}

/** A tap that runs a [BudsActionService] action (a distinct URI per button, so the system keeps them apart). */
private fun service(context: Context, action: String, key: String, extras: Intent.() -> Unit): Action =
    actionStartService(
        BudsActionService.intent(context, action).setData("studio-widget://$action/$key".toUri()).apply(extras),
        isForegroundService = true,
    )

/**
 * The curve as a white line on a transparent bitmap of exactly [w] × [h] pixels (tinted by the widget), so it is
 * never scaled; a flat line when there is none.
 */
private fun curveBitmap(curve: List<Float>, w: Int, h: Int, density: Float): Bitmap {
    val bitmap = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val zero = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55FFFFFF; strokeWidth = 1f * density }
    canvas.drawLine(0f, h / 2f, w.toFloat(), h / 2f, zero)
    if (curve.size < 2) return bitmap
    val span = curve.span()
    val pad = 2.5f * density
    val path = Path()
    curve.forEachIndexed { i, db ->
        val x = pad + (w - 2 * pad) * i / (curve.size - 1)
        val y = h / 2f - (db / span) * (h / 2f - pad)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt(); style = Paint.Style.STROKE; strokeWidth = 2.5f * density
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    })
    return bitmap
}
