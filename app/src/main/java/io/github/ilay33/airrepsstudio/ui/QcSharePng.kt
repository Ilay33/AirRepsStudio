package io.github.ilay33.airrepsstudio.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.ui.share.shareFile
import java.io.ByteArrayOutputStream
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Everything the shared QC image may show. Deliberately no serial, Bluetooth
 * address or device name fields, so they cannot leak into the PNG.
 * [driverCode] is BudsState.writeAccess.name; labels in the image are English,
 * like the EQ share poster, since QC cards are shared internationally.
 */
internal data class QcPngData(
    val modelName: String,
    val chipset: String,
    val firmware: String,
    val batteryLeft: Int?,
    val batteryRight: Int?,
    val batteryCase: Int?,
    val listeningMode: String,
    val driverCode: String,
    val connected: Boolean,
    val identityPresent: Int? = null,
    val identityTotal: Int? = null,
    val appleModeOn: Boolean? = null,
    val demo: Boolean = false,
)

/** "Share QC PNG" button for the QC card: renders 1200x675 and opens the share sheet. */
@Composable
internal fun QcSharePngButton(data: QcPngData) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    Column {
        ActionPill(
            if (busy) stringResource(R.string.panel_qc_sharing)
            else stringResource(R.string.panel_qc_share_png),
            {
                if (!busy) {
                    busy = true; failed = false
                    scope.launch {
                        val png = withContext(Dispatchers.Default) {
                            runCatching { QcPng.render(data) }.getOrNull()
                        }
                        busy = false
                        if (png != null) shareFile(context, png, "airreps-qc.png", "image/png")
                        else failed = true
                    }
                }
            },
            primary = false, enabled = !busy, compact = true,
        )
        if (failed) {
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.panel_qc_share_failed),
                color = StudioDesign.secondary, fontSize = 12.sp)
        }
    }
}

/** Canvas renderer for the QC card image, mirroring the site's 1200x675 card. */
internal object QcPng {
    const val WIDTH = 1200
    const val HEIGHT = 675

    private const val BG = 0xFF0F0F10.toInt()
    private const val INK = 0xFFF3F2EF.toInt()
    private const val MUTED = 0xFFA8A7A3.toInt()
    private const val FAINT = 0xFF7C7B77.toInt()
    private const val ACCENT = 0xFF5CA9BE.toInt()
    private const val CORAL = 0xFFEC645D.toInt()
    private const val GOOD = 0xFF5FCF8F.toInt()
    private const val WARN = 0xFFF0B44C.toInt()
    private const val BAD = 0xFFF2555A.toInt()
    private const val CELL = 0x14FFFFFF
    private const val CELL_EDGE = 0x1FFFFFFF

    fun render(data: QcPngData, when_: Date = Date()): ByteArray {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        draw(canvas, data, when_)
        return ByteArrayOutputStream().also {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()
    }

    private fun paint(color: Int, size: Float, bold: Boolean = false, mono: Boolean = false) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = Typeface.create(
                if (mono) Typeface.MONOSPACE else Typeface.DEFAULT,
                if (bold) Typeface.BOLD else Typeface.NORMAL,
            )
        }

    private fun ellipsize(p: Paint, text: String, maxWidth: Float): String {
        if (p.measureText(text) <= maxWidth) return text
        val count = p.breakText(text, true, maxWidth - p.measureText("…"), null)
        return text.take(count.coerceAtLeast(0)) + "…"
    }

    private fun draw(canvas: Canvas, data: QcPngData, when_: Date) {
        canvas.drawColor(BG)
        // Soft accent/coral glows, top brand hairline (site card).
        val glow = Paint(Paint.ANTI_ALIAS_FLAG)
        glow.color = ACCENT; glow.alpha = 42
        canvas.drawCircle(170f, -40f, 420f, glow)
        glow.color = CORAL; glow.alpha = 36
        canvas.drawCircle(1160f, 740f, 440f, glow)
        val hair = Paint()
        for (x in 0 until WIDTH step 4) {
            val t = x.toFloat() / WIDTH
            hair.color = blend(ACCENT, CORAL, t)
            canvas.drawRect(x.toFloat(), 0f, x + 4f, 3f, hair)
        }

        // Header: wordmark + eyebrow.
        val brand = paint(INK, 40f, bold = true)
        canvas.drawText("AirReps", 52f, 82f, paint(ACCENT, 40f, bold = true))
        canvas.drawText("Studio", 52f + brand.measureText("AirReps") + 12f, 82f, brand)
        val eyebrow = paint(FAINT, 19f, bold = true).apply { letterSpacing = 0.22f }
        canvas.drawText("QC · AUTHENTICITY CARD", 54f, 116f, eyebrow)

        // Driver pill, top-right. Demo is labelled, never dressed as verified.
        val pillText = when {
            data.demo -> "DEMO · SIMULATED"
            data.driverCode == "VERIFIED" -> "VERIFIED DRIVER"
            data.driverCode == "EXPERIMENTAL" -> "EXPERIMENTAL"
            else -> "READ ONLY"
        }
        val pillColor = if (data.demo) WARN else GOOD
        val pillPaint = paint(pillColor, 20f, bold = true).apply { letterSpacing = 0.14f }
        val pillWidth = pillPaint.measureText(pillText) + 56f
        val pill = RectF(WIDTH - 52f - pillWidth, 44f, WIDTH - 52f, 96f)
        val pillFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pillColor; alpha = 30 }
        val pillEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pillColor; alpha = 115; style = Paint.Style.STROKE; strokeWidth = 2f
        }
        canvas.drawRoundRect(pill, 26f, 26f, pillFill)
        canvas.drawRoundRect(pill, 26f, 26f, pillEdge)
        canvas.drawText(pillText, pill.left + 28f, 77f, pillPaint)

        // Left column: model, chipset, firmware, battery rings.
        canvas.drawText("MODEL", 52f, 196f, paint(FAINT, 18f, bold = true).apply { letterSpacing = 0.2f })
        var titleSize = 54f
        var title = paint(INK, titleSize, bold = true)
        while (title.measureText(data.modelName) > 520f && titleSize > 34f) {
            titleSize -= 4f; title = paint(INK, titleSize, bold = true)
        }
        canvas.drawText(ellipsize(title, data.modelName, 520f), 52f, 256f, title)
        canvas.drawText(ellipsize(paint(ACCENT, 24f, bold = true), data.chipset.uppercase(), 520f),
            52f, 300f, paint(ACCENT, 24f, bold = true))
        canvas.drawText("FIRMWARE", 52f, 356f, paint(FAINT, 18f, bold = true).apply { letterSpacing = 0.2f })
        val fw = paint(INK, 27f, mono = true)
        canvas.drawText(ellipsize(fw, data.firmware, 520f), 52f, 394f, fw)

        val batteries = listOf(
            "LEFT" to data.batteryLeft, "RIGHT" to data.batteryRight, "CASE" to data.batteryCase,
        )
        batteries.forEachIndexed { i, (label, value) ->
            val cx = 110f + i * 180f
            val cy = 492f
            val ringBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CELL_EDGE; style = Paint.Style.STROKE; strokeWidth = 9f
            }
            canvas.drawCircle(cx, cy, 44f, ringBg)
            if (value != null) {
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = when { value <= 20 -> BAD; value <= 35 -> WARN; else -> GOOD }
                    style = Paint.Style.STROKE; strokeWidth = 9f; strokeCap = Paint.Cap.ROUND
                }
                canvas.drawArc(RectF(cx - 44f, cy - 44f, cx + 44f, cy + 44f),
                    -90f, 360f * value.coerceIn(0, 100) / 100f, false, ring)
            }
            val pct = paint(if (value == null) FAINT else INK, 30f, bold = true, mono = true)
            val pctText = value?.let { "$it%" } ?: "—"
            canvas.drawText(pctText, cx - pct.measureText(pctText) / 2, cy + 11f, pct)
            val labelPaint = paint(FAINT, 17f, bold = true).apply { letterSpacing = 0.18f }
            canvas.drawText(label, cx - labelPaint.measureText(label) / 2, cy + 78f, labelPaint)
        }

        // Right column: spec cells. No serial / MAC / name rows exist here.
        val rows = buildList {
            add("LISTENING MODE" to data.listeningMode)
            add("DRIVER" to when (data.driverCode) {
                "VERIFIED" -> "Verified driver"
                "EXPERIMENTAL" -> "Experimental"
                else -> "Read only"
            })
            add("CONNECTION" to if (data.connected) "Connected" else "Not connected")
            if (data.identityPresent != null && data.identityTotal != null) {
                add("IDENTITY RECORDS" to "${data.identityPresent}/${data.identityTotal} present")
            }
            data.appleModeOn?.let { add("APPLE MODE" to if (it) "On" else "Off") }
        }
        val cellX = 640f
        val cellW = WIDTH - 52f - cellX
        // Five cells (identity + Apple mode) shrink so they clear the footer.
        val cellH = if (rows.size > 4) 72f else 86f
        val cellGap = if (rows.size > 4) 10f else 14f
        rows.take(5).forEachIndexed { i, (label, value) ->
            val top = 168f + i * (cellH + cellGap)
            val rect = RectF(cellX, top, cellX + cellW, top + cellH)
            canvas.drawRoundRect(rect, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CELL })
            canvas.drawRoundRect(rect, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CELL_EDGE; style = Paint.Style.STROKE; strokeWidth = 1.5f
            })
            canvas.drawText(label, cellX + 24f, top + cellH / 2 - 8f,
                paint(FAINT, 17f, bold = true).apply { letterSpacing = 0.18f })
            val valuePaint = paint(INK, 28f)
            canvas.drawText(ellipsize(valuePaint, value, cellW - 48f), cellX + 24f, top + cellH - 16f, valuePaint)
        }

        // Footer.
        val line = Paint().apply { color = CELL_EDGE; strokeWidth = 1.5f }
        canvas.drawLine(52f, 604f, WIDTH - 52f, 604f, line)
        val stamp = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(when_)
        val footer = paint(if (data.demo) WARN else MUTED, 20f)
        canvas.drawText(
            if (data.demo) "Simulated demo device, not a real QC result · $stamp"
            else "Read live over Bluetooth · $stamp",
            52f, 644f, footer,
        )
        val site = paint(FAINT, 20f)
        val siteText = "studio.airpodsreplicas.com"
        canvas.drawText(siteText, WIDTH - 52f - site.measureText(siteText), 644f, site)
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun channel(shift: Int): Int {
            val ca = (a shr shift) and 0xFF
            val cb = (b shr shift) and 0xFF
            return (ca + (cb - ca) * t).toInt()
        }
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }
}
