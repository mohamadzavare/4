package com.remy.kelaseman

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

/**
 * تخته‌ی نیتیو — همان فرمت op وب (public/whiteboard.js):
 * مختصات نرمال‌شده‌ی ۰ تا ۱ تا در هر اندازه‌ای درست رندر شود.
 *   {kind:'stroke', tool:'pen'|'eraser', color, size, pts:[[x,y],...]}
 *   {kind:'shape', tool:'line'|'rect'|'circle', color, size, x1,y1,x2,y2}
 *   {kind:'text', color, size, x, y, text}
 *
 * پاک‌کن با BlendMode.Clear در همان گذر رسم، ضربه‌های قبلی را پاک می‌کند —
 * مثل destination-out در بوم وب.
 */
sealed interface BoardOp {
    fun toJson(): JSONObject

    data class Stroke(
        val tool: String, // pen | eraser
        val color: String,
        val size: Float,
        val pts: List<Pair<Float, Float>>,
    ) : BoardOp {
        override fun toJson(): JSONObject = JSONObject().apply {
            put("kind", "stroke")
            put("tool", tool)
            put("color", color)
            put("size", size.toDouble())
            put("pts", JSONArray(pts.map { JSONArray(listOf(it.first.toDouble(), it.second.toDouble())) }))
        }
    }

    data class Shape(
        val tool: String, // line | rect | circle
        val color: String,
        val size: Float,
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
    ) : BoardOp {
        override fun toJson(): JSONObject = JSONObject().apply {
            put("kind", "shape")
            put("tool", tool)
            put("color", color)
            put("size", size.toDouble())
            put("x1", x1.toDouble())
            put("y1", y1.toDouble())
            put("x2", x2.toDouble())
            put("y2", y2.toDouble())
        }
    }

    data class TextOp(
        val color: String,
        val size: Float,
        val x: Float,
        val y: Float,
        val text: String,
    ) : BoardOp {
        override fun toJson(): JSONObject = JSONObject().apply {
            put("kind", "text")
            put("color", color)
            put("size", size.toDouble())
            put("x", x.toDouble())
            put("y", y.toDouble())
            put("text", text)
        }
    }

    companion object {
        fun fromJson(o: JSONObject): BoardOp? {
            return try {
                when (o.optString("kind")) {
                    "stroke" -> {
                        val pts = mutableListOf<Pair<Float, Float>>()
                        val arr = o.optJSONArray("pts")
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val p = arr.optJSONArray(i) ?: continue
                                pts.add(Pair(p.optDouble(0).toFloat(), p.optDouble(1).toFloat()))
                            }
                        }
                        if (pts.isEmpty()) return null
                        Stroke(
                            tool = o.optString("tool", "pen"),
                            color = o.optString("color", "#e11d48"),
                            size = o.optDouble("size", 4.0).toFloat(),
                            pts = pts,
                        )
                    }
                    "shape" -> Shape(
                        tool = o.optString("tool", "line"),
                        color = o.optString("color", "#e11d48"),
                        size = o.optDouble("size", 4.0).toFloat(),
                        x1 = o.optDouble("x1").toFloat(),
                        y1 = o.optDouble("y1").toFloat(),
                        x2 = o.optDouble("x2").toFloat(),
                        y2 = o.optDouble("y2").toFloat(),
                    )
                    "text" -> TextOp(
                        color = o.optString("color", "#e11d48"),
                        size = o.optDouble("size", 16.0).toFloat(),
                        x = o.optDouble("x").toFloat(),
                        y = o.optDouble("y").toFloat(),
                        text = o.optString("text"),
                    )
                    else -> null
                }
            } catch (e: Exception) {
                null
            }
        }
    }
}

fun parseBoardColor(hex: String): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (e: Exception) {
        Color(0xFFE11D48)
    }
}

/** رنگ‌های پیش‌فرض قلم — مثل وب. */
val BOARD_COLORS = listOf("#e11d48", "#059669", "#d97706", "#ea580c", "#6b7280", "#111827")

class WhiteboardState {
    val ops = mutableStateListOf<BoardOp>()

    var tool by mutableStateOf("pen") // pen | eraser | line | rect | circle | text
    var color by mutableStateOf("#e11d48")
    var size by mutableStateOf(4f)

    var canDraw by mutableStateOf(false)

    /** پیش‌نمایش ضربه‌ی در حال کشیدن (هنوز op نشده). */
    var previewStroke by mutableStateOf<BoardOp.Stroke?>(null)
    var previewShape by mutableStateOf<BoardOp.Shape?>(null)

    fun apply(op: BoardOp) {
        ops.add(op)
    }

    fun applyJson(o: JSONObject) {
        BoardOp.fromJson(o)?.let { ops.add(it) }
    }

    fun clear() {
        ops.clear()
        previewStroke = null
        previewShape = null
    }

    /** ضخامت خط در وب بر حسب پیکسل بوم است؛ با عرض بوم مقیاس می‌گیرد (مرجع ۸۰۰). */
    private fun scaledWidth(opSize: Float, canvasWidth: Float): Float =
        maxOf(1f, opSize * canvasWidth / 800f)

    fun drawInto(scope: DrawScope, canvasSize: Size, textMeasurer: TextMeasurer) {
        for (op in ops) drawOp(scope, canvasSize, textMeasurer, op)
        previewStroke?.let { drawOp(scope, canvasSize, textMeasurer, it) }
        previewShape?.let { drawOp(scope, canvasSize, textMeasurer, it) }
    }

    private fun drawOp(scope: DrawScope, canvasSize: Size, textMeasurer: TextMeasurer, op: BoardOp) {
        with(scope) {
            when (op) {
                is BoardOp.Stroke -> {
                    val isEraser = op.tool == "eraser"
                    val width = if (isEraser) scaledWidth(op.size, canvasSize.width) * 3f else scaledWidth(op.size, canvasSize.width)
                    val path = Path()
                    op.pts.forEachIndexed { i, p ->
                        val pt = Offset(p.first * canvasSize.width, p.second * canvasSize.height)
                        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                    }
                    drawPath(
                        path = path,
                        color = parseBoardColor(op.color),
                        style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        blendMode = if (isEraser) BlendMode.Clear else BlendMode.SrcOver,
                    )
                }
                is BoardOp.Shape -> {
                    val width = scaledWidth(op.size, canvasSize.width)
                    val color = parseBoardColor(op.color)
                    val p1 = Offset(op.x1 * canvasSize.width, op.y1 * canvasSize.height)
                    val p2 = Offset(op.x2 * canvasSize.width, op.y2 * canvasSize.height)
                    val style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    when (op.tool) {
                        "line" -> drawLine(color, p1, p2, width, StrokeCap.Round)
                        "rect" -> drawRect(
                            color = color,
                            topLeft = Offset(minOf(p1.x, p2.x), minOf(p1.y, p2.y)),
                            size = Size(kotlin.math.abs(p2.x - p1.x), kotlin.math.abs(p2.y - p1.y)),
                            style = style,
                        )
                        "circle" -> {
                            val cx = (p1.x + p2.x) / 2f
                            val cy = (p1.y + p2.y) / 2f
                            // بیضی مثل ellipse وب (دو شعاع جدا)
                            val path = Path()
                            val rx = kotlin.math.abs(p2.x - p1.x) / 2f
                            val ry = kotlin.math.abs(p2.y - p1.y) / 2f
                            // Path تقریبی بیضی با دو قوس
                            path.moveTo(cx + rx, cy)
                            path.cubicTo(cx + rx, cy + ry * 0.5523f, cx + rx * 0.5523f, cy + ry, cx, cy + ry)
                            path.cubicTo(cx - rx * 0.5523f, cy + ry, cx - rx, cy + ry * 0.5523f, cx - rx, cy)
                            path.cubicTo(cx - rx, cy - ry * 0.5523f, cx - rx * 0.5523f, cy - ry, cx, cy - ry)
                            path.cubicTo(cx + rx * 0.5523f, cy - ry, cx + rx, cy - ry * 0.5523f, cx + rx, cy)
                            path.close()
                            drawPath(path, color, style = style)
                        }
                    }
                }
                is BoardOp.TextOp -> {
                    val fontPx = maxOf(14f, op.size * canvasSize.width / 800f)
                    drawText(
                        textMeasurer = textMeasurer,
                        text = op.text,
                        topLeft = Offset(op.x * canvasSize.width, op.y * canvasSize.height),
                        style = TextStyle(
                            color = parseBoardColor(op.color),
                            fontSize = fontPx.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * بوم تخته: لمس برای قلم/پاک‌کن/شکل، ضربه برای متن.
 * op نهایی با onOp به سرور فرستاده می‌شود؛ پیش‌نمایش فقط محلی است.
 */
@Composable
fun WhiteboardCanvas(
    state: WhiteboardState,
    textMeasurer: TextMeasurer,
    onOp: (BoardOp) -> Unit,
    onTextTap: (x: Float, y: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(4f / 3f)
            .pointerInput(state.tool, state.canDraw) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (!state.canDraw) return@awaitEachGesture
                    val startX = (down.position.x / size.width).coerceIn(0f, 1f)
                    val startY = (down.position.y / size.height).coerceIn(0f, 1f)
                    if (state.tool == "text") {
                        onTextTap(startX, startY)
                        return@awaitEachGesture
                    }
                    val pts = mutableListOf(Pair(startX, startY))
                    var endX = startX
                    var endY = startY
                    drag(down.id) { change ->
                        val x = (change.position.x / size.width).coerceIn(0f, 1f)
                        val y = (change.position.y / size.height).coerceIn(0f, 1f)
                        endX = x
                        endY = y
                        if (state.tool == "pen" || state.tool == "eraser") {
                            pts.add(Pair(x, y))
                            state.previewStroke = BoardOp.Stroke(state.tool, state.color, state.size, pts.toList())
                        } else {
                            state.previewShape = BoardOp.Shape(state.tool, state.color, state.size, startX, startY, x, y)
                        }
                        change.consume()
                    }
                    when (state.tool) {
                        "pen", "eraser" -> {
                            state.previewStroke = null
                            if (pts.size < 2) pts.add(pts[0])
                            val op = BoardOp.Stroke(state.tool, state.color, state.size, pts.toList())
                            state.apply(op)
                            onOp(op)
                        }
                        "line", "rect", "circle" -> {
                            state.previewShape = null
                            val op = BoardOp.Shape(state.tool, state.color, state.size, startX, startY, endX, endY)
                            state.apply(op)
                            onOp(op)
                        }
                    }
                }
            },
    ) {
        state.drawInto(this, size, textMeasurer)
    }
}
