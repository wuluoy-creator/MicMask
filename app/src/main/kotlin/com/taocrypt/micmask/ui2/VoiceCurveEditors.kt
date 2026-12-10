package com.taocrypt.micmask.ui2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/** Draggable curve editor for pitch and EQ. */
@Composable
internal fun CurveEditor(
    values: List<Float>,
    minValue: Float,
    maxValue: Float,
    step: Float,
    labels: List<String>,
    unit: String,
    description: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onCommit: (List<Float>) -> Unit,
) {
    val points = remember(values) { mutableStateOf(values.toList()) }
    var draft by points
    val commit by rememberUpdatedState(onCommit)
    val line = MiuixTheme.colorScheme.primary
    val grid = MiuixTheme.colorScheme.secondaryContainer
    val labelColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val background = MiuixTheme.colorScheme.background
    val leftInset = 18.dp
    val rightInset = 18.dp
    val topInset = 10.dp
    val bottomInset = 10.dp

    Canvas(
        modifier.fillMaxWidth().height(142.dp)
            .semantics { contentDescription = description }
            .pointerInput(values, enabled) {
                if (!enabled) return@pointerInput
                val left = leftInset.toPx()
                val right = size.width - rightInset.toPx()
                val top = topInset.toPx()
                val bottom = size.height - bottomInset.toPx()
                var selected = -1
                var current = points.value
                detectDragGestures(
                    onDragStart = { touch ->
                        current = points.value
                        selected = current.indices.minByOrNull { i ->
                            abs((left + (right - left) * i / (current.size - 1).coerceAtLeast(1)) - touch.x)
                        } ?: -1
                    },
                    onDrag = { change, _ ->
                        if (selected >= 0 && current.isNotEmpty()) {
                            val fraction = ((change.position.y - top) / (bottom - top)).coerceIn(0f, 1f)
                            val raw = maxValue - fraction * (maxValue - minValue)
                            val snapped = ((raw / step).roundToInt() * step).coerceIn(minValue, maxValue)
                            current = current.toMutableList().also { it[selected] = snapped }
                            points.value = current
                            change.consume()
                        }
                    },
                    onDragEnd = { if (selected >= 0) commit(current); selected = -1 },
                    onDragCancel = { points.value = values; selected = -1 },
                )
            },
    ) {
        if (draft.isEmpty()) return@Canvas
        val left = leftInset.toPx()
        val right = size.width - rightInset.toPx()
        val top = topInset.toPx()
        val bottom = size.height - bottomInset.toPx()
        val plotHeight = bottom - top
        for (i in 0..4) {
            val y = top + plotHeight * i / 4f
            drawLine(grid.copy(alpha = if (i == 2) 0.9f else 0.55f), Offset(left, y), Offset(right, y), 1.dp.toPx())
        }
        for (i in draft.indices) {
            val x = left + (right - left) * i / (draft.size - 1).coerceAtLeast(1)
            drawLine(grid.copy(alpha = 0.45f), Offset(x, top), Offset(x, bottom), 1.dp.toPx())
        }
        val path = Path()
        draft.forEachIndexed { i, value ->
            val x = left + (right - left) * i / (draft.size - 1).coerceAtLeast(1)
            val y = bottom - ((value - minValue) / (maxValue - minValue)).coerceIn(0f, 1f) * plotHeight
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, line, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        draft.forEachIndexed { i, value ->
            val x = left + (right - left) * i / (draft.size - 1).coerceAtLeast(1)
            val y = bottom - ((value - minValue) / (maxValue - minValue)).coerceIn(0f, 1f) * plotHeight
            drawCircle(background, radius = 9.dp.toPx(), center = Offset(x, y))
            drawCircle(line, radius = 6.dp.toPx(), center = Offset(x, y))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        labels.forEachIndexed { i, label ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, fontSize = 10.sp, color = labelColor, maxLines = 1)
                Text("%+.1f%s".format(draft.getOrElse(i) { 0f }, unit), fontSize = 10.sp, color = line, maxLines = 1)
            }
        }
    }
}
