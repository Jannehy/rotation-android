package org.rotationmusic.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.rotationmusic.app.core.ClockInfo
import org.rotationmusic.app.core.DayEntry
import org.rotationmusic.app.core.Format
import org.rotationmusic.app.core.MonthEntry
import org.rotationmusic.app.kit.*
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Every chart is one drawing: as many small boxes as a heat map has hours
 * would each be measured and laid out while the page scrolls.
 */

/** The small upright numbers at an axis. */
private val axis = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 9.sp)

/** Three or four round numbers from nothing to at least [peak]. */
private fun ticks(peak: Int): List<Int> {
    var step = 1
    while (true) {
        for (k in intArrayOf(1, 2, 5)) if (step * k * 3 >= peak) return (0..3).map { it * step * k }.let { all -> if (all[2] >= peak) all.dropLast(1) else all }
        step *= 10
    }
}

/** Plays per day. The read-out stands over the chart and follows the finger: under it would be the thumb. */
@Composable
fun TimelineChart(days: List<DayEntry>, plays: (Int) -> String) {
    if (days.isEmpty()) return
    val palette = LocalPalette.current
    val measurer = rememberTextMeasurer()
    var selected by remember(days) { mutableStateOf<Int?>(null) }
    val marks = remember(days) { ticks(days.maxOf { it.plays }.coerceAtLeast(1)) }
    val left = 26.dp
    fun at(x: Float, from: Float, width: Float) = ((x - from) / (width - from) * (days.size - 1)).roundToInt().coerceIn(0, days.size - 1)

    Column(Modifier.height(176.dp)) {
        Box(Modifier.fillMaxWidth().height(26.dp), contentAlignment = Alignment.CenterStart) {
            selected?.let { index ->
                val day = days[index]
                Text(
                    "${Format.day(day.date, long = true)} · ${plays(day.plays)}",
                    Modifier.layout { measurable, constraints ->
                        // Centred on the point, but never pushed off either edge.
                        val it = measurable.measure(constraints.copy(minWidth = 0))
                        val from = left.toPx()
                        val x = from + (constraints.maxWidth - from) * index / (days.size - 1).coerceAtLeast(1) - it.width / 2
                        layout(constraints.maxWidth, it.height) { it.place(x.roundToInt().coerceIn(0, (constraints.maxWidth - it.width).coerceAtLeast(0)), 0) }
                    }.background(palette.fill, CircleShape).padding(horizontal = 9.dp, vertical = 4.dp),
                    Type.caption.digits(), maxLines = 1,
                )
            }
        }
        Box(
            Modifier.fillMaxWidth().weight(1f)
                .pointerInput(days) {
                    detectHorizontalDragGestures(onDragEnd = { selected = null }, onDragCancel = { selected = null }) { change, _ ->
                        change.consume()
                        selected = at(change.position.x, left.toPx(), size.width.toFloat())
                    }
                }
                .pointerInput(days) { detectTapGestures { selected = at(it.x, left.toPx(), size.width.toFloat()) } }
                .drawWithCache {
                    val from = left.toPx()
                    val foot = size.height - 18.dp.toPx()
                    val head = 6.dp.toPx()
                    val step = if (days.size > 1) (size.width - from) / (days.size - 1) else 0f
                    val top = marks.last().toFloat()
                    fun y(value: Float) = foot - value / top * (foot - head)
                    val line = Path().apply {
                        days.forEachIndexed { i, day -> val x = from + i * step; if (i == 0) moveTo(x, y(day.plays.toFloat())) else lineTo(x, y(day.plays.toFloat())) }
                    }
                    val area = Path().apply {
                        addPath(line)
                        lineTo(from + (days.size - 1) * step, foot)
                        lineTo(from, foot)
                        close()
                    }
                    val fill = Brush.verticalGradient(listOf(palette.accent.copy(alpha = 0.38f), Color.Transparent), head, foot)
                    val stroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val style = Type.caption2.digits().copy(color = palette.secondary)
                    val numbers = marks.map { measurer.measure(Format.number(it), style) }
                    val first = measurer.measure(Format.day(days.first().date), style)
                    val last = measurer.measure(Format.day(days.last().date), style)
                    val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
                    onDrawBehind {
                        marks.forEachIndexed { i, mark ->
                            val h = y(mark.toFloat())
                            drawLine(palette.separator, Offset(from, h), Offset(size.width, h), 0.5.dp.toPx())
                            drawText(numbers[i], topLeft = Offset(from - 6.dp.toPx() - numbers[i].size.width, h - numbers[i].size.height / 2))
                        }
                        drawPath(area, fill)
                        drawPath(line, palette.accent, style = stroke)
                        drawText(first, topLeft = Offset(from, foot + 4.dp.toPx()))
                        if (days.size > 1) drawText(last, topLeft = Offset(size.width - last.size.width, foot + 4.dp.toPx()))
                        selected?.let { i ->
                            val x = from + i * step
                            drawLine(palette.secondary, Offset(x, 0f), Offset(x, foot), 1.dp.toPx(), pathEffect = dash, alpha = 0.5f)
                            drawCircle(palette.accent, 5.dp.toPx(), Offset(x, y(days[i].plays.toFloat())))
                        }
                    }
                },
        )
    }
}

/** The hours of the day drawn as a record: each spoke one hour. */
@Composable
fun RecordClock(clock: ClockInfo, plays: (Int) -> String) {
    val hours = clock.hours
    val palette = LocalPalette.current
    val measurer = rememberTextMeasurer()
    var touched by remember(clock) { mutableStateOf<Int?>(null) }
    val shown = touched ?: clock.peakHour
    val peak = (hours.maxOrNull() ?: 1).coerceAtLeast(1)

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.size(230.dp)
                // Reading a round chart means moving in every direction, so it waits for a press.
                .pointerInput(clock) {
                    detectDragGesturesAfterLongPress(onDragEnd = { touched = null }, onDragCancel = { touched = null }) { change, _ ->
                        touched = hourAt(change.position, size.width.toFloat(), size.height.toFloat())
                    }
                }
                .pointerInput(clock) { detectTapGestures { touched = hourAt(it, size.width.toFloat(), size.height.toFloat()) } }
                .drawWithCache {
                    val side = min(size.width, size.height)
                    val centre = Offset(size.width / 2, size.height / 2)
                    val outer = side * 0.40f
                    val inner = side * 0.16f
                    val names = (0..21 step 3).map { it to measurer.measure("$it", axis.copy(color = palette.tertiary)) }
                    onDrawBehind {
                        val ring = Stroke(1.dp.toPx())
                        drawCircle(palette.secondary, outer, centre, 0.3f, ring)
                        drawCircle(palette.secondary, inner, centre, 0.3f, ring)
                        for (hour in 0 until 24) {
                            val part = hours.getOrElse(hour) { 0 }.toFloat() / peak
                            val angle = (hour / 24.0 * 2 * Math.PI - Math.PI / 2).toFloat()
                            val way = Offset(cos(angle), sin(angle))
                            drawLine(
                                palette.accent, centre + way * inner, centre + way * (inner + (outer - inner) * part), side * 0.026f, StrokeCap.Round,
                                alpha = if (shown == hour) 1f else 0.25f + part * 0.7f,
                            )
                        }
                        names.forEach { (hour, text) ->
                            val angle = (hour / 24.0 * 2 * Math.PI - Math.PI / 2).toFloat()
                            val at = centre + Offset(cos(angle), sin(angle)) * (outer + side * 0.055f)
                            drawText(text, topLeft = at - Offset(text.size.width / 2f, text.size.height / 2f))
                        }
                        drawCircle(palette.secondary, side * 0.0175f, centre, 0.5f)
                    }
                },
        )
        Text(shown?.let { "${Format.hour(it)} · ${plays(hours.getOrElse(it) { 0 })}" } ?: "", style = Type.caption.digits(), color = palette.secondary)
    }
}

private fun hourAt(position: Offset, width: Float, height: Float): Int {
    var angle = atan2(position.y - height / 2, position.x - width / 2) + (Math.PI / 2).toFloat()
    if (angle < 0) angle += (2 * Math.PI).toFloat()
    return ((angle / (2 * Math.PI) * 24).roundToInt()) % 24
}

/** Weekday against hour of day. */
@Composable
fun Heatmap(matrix: List<List<Int>>) {
    if (matrix.isEmpty()) return
    val palette = LocalPalette.current
    val measurer = rememberTextMeasurer()
    val rows = matrix.take(7)
    val peak = remember(matrix) { (rows.maxOf { it.maxOrNull() ?: 0 }).coerceAtLeast(1) }
    // Square cells: the drawing's height follows from its width.
    Box(Modifier.fillMaxWidth().layout { measurable, constraints ->
        val gap = 2.dp.toPx()
        val cell = (constraints.maxWidth - 28.dp.toPx() - 23 * gap) / 24
        val height = (rows.size * (cell + gap) + 13.dp.toPx()).roundToInt()
        val it = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(constraints.maxWidth, height))
        layout(it.width, it.height) { it.place(0, 0) }
    }.drawWithCache {
        val gap = 2.dp.toPx()
        val left = 28.dp.toPx()
        val cell = (size.width - left - 23 * gap) / 24
        val style = axis.copy(color = palette.tertiary)
        val names = rows.indices.map { measurer.measure(Format.weekdays.getOrElse(it) { "" }, style, maxLines = 1, softWrap = false) }
        val hours = listOf(0, 6, 12, 18).map { it to measurer.measure("$it", style) }
        val round = CornerRadius(2.dp.toPx())
        onDrawBehind {
            rows.forEachIndexed { day, row ->
                val y = day * (cell + gap)
                drawText(names[day], topLeft = Offset(left - 5.dp.toPx() - names[day].size.width, y + (cell - names[day].size.height) / 2))
                for (hour in 0 until 24) {
                    val value = row.getOrElse(hour) { 0 }
                    val at = Offset(left + hour * (cell + gap), y)
                    if (value == 0) drawRoundRect(palette.fill, at, Size(cell, cell), round, alpha = 0.7f)
                    else drawRoundRect(palette.accent, at, Size(cell, cell), round, alpha = 0.18f + value.toFloat() / peak * 0.82f)
                }
            }
            hours.forEach { (hour, text) -> drawText(text, topLeft = Offset(left + hour * (cell + gap), rows.size * (cell + gap) + 1.dp.toPx())) }
        }
    })
}

/** Upright bars side by side. */
@Composable
fun Bars(values: List<Int>, height: androidx.compose.ui.unit.Dp, gap: androidx.compose.ui.unit.Dp, color: Color, modifier: Modifier = Modifier, round: androidx.compose.ui.unit.Dp = 3.dp, alpha: (Int, Int) -> Float) {
    val peak = (values.maxOrNull() ?: 1).coerceAtLeast(1)
    Canvas(modifier.fillMaxWidth().height(height)) {
        val g = gap.toPx()
        val w = (size.width - g * (values.size - 1)) / values.size.coerceAtLeast(1)
        values.forEachIndexed { i, value ->
            val h = (size.height * value / peak).coerceAtLeast(3.dp.toPx())
            drawRoundRect(color, Offset(i * (w + g), size.height - h), Size(w, h), CornerRadius(minOf(round.toPx(), w / 2)), alpha = alpha(i, value))
        }
    }
}

/** The twelve months of a Wrapped year. */
@Composable
fun MonthBars(months: List<MonthEntry>, selected: Int?, onSelect: (Int) -> Unit, plays: (Int) -> String) {
    if (months.isEmpty()) return
    val palette = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Bars(
            months.map { it.plays }, 110.dp, 4.dp, palette.accent,
            Modifier.pointerInput(months) { detectTapGestures { onSelect((it.x / size.width * 12).toInt().coerceIn(0, 11) + 1) } }
                .pointerInput(months) {
                    detectHorizontalDragGestures { change, _ -> change.consume(); onSelect((change.position.x / size.width * 12).toInt().coerceIn(0, 11) + 1) }
                },
        ) { i, _ -> if (selected == months[i].month) 1f else 0.55f }
        AxisRow(Format.months.map { it.take(1) }, centred = true)
        val entry = selected?.let { months.getOrNull(it - 1) }
        Text(entry?.let { "${Format.months.getOrElse(it.month - 1) { "" }} · ${plays(it.plays)}" } ?: "", Modifier.padding(top = 4.dp), Type.caption.digits(), palette.secondary)
    }
}

/** Names of equal room under a row of bars. */
@Composable
fun AxisRow(names: List<String>, centred: Boolean = false) {
    Row {
        names.forEach { name ->
            Text(name, Modifier.weight(1f), axis.copy(fontSize = 10.sp), LocalPalette.current.tertiary, maxLines = 1, align = if (centred) androidx.compose.ui.text.style.TextAlign.Center else androidx.compose.ui.text.style.TextAlign.Start)
        }
    }
}
