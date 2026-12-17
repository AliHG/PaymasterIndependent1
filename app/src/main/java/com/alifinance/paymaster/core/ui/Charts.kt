package com.alifinance.paymaster.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.alifinance.paymaster.core.common.Money
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

data class Slice(val key: Long?, val label: String, val value: Long, val color: Color)

/**
 * Donut chart with a legend. Tapping a slice (or a legend row) selects it; [onSelect] receives
 * the slice key, or null when the selection is cleared by tapping it again.
 */
@Composable
fun DonutChart(
    slices: List<Slice>,
    currency: String,
    selectedKey: Long?,
    onSelect: (Long?) -> Unit,
    centerLabel: String,
    modifier: Modifier = Modifier,
) {
    val total = slices.sumOf { it.value }.coerceAtLeast(1)
    val selected = slices.firstOrNull { it.key == selectedKey && selectedKey != null }
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
            Canvas(
                Modifier.size(200.dp).semantics { contentDescription = centerLabel }
                    .pointerInput(slices) {
                        detectTapGestures { p ->
                            val c = Offset(size.width / 2f, size.height / 2f)
                            val r = minOf(size.width, size.height) / 2f
                            val d = hypot(p.x - c.x, p.y - c.y)
                            if (d < r * 0.45f || d > r) return@detectTapGestures
                            var angle = (atan2(p.y - c.y, p.x - c.x) * 180 / PI).toFloat() + 90f
                            if (angle < 0) angle += 360f
                            var acc = 0f
                            for (s in slices) {
                                val sweep = 360f * s.value / total
                                if (angle >= acc && angle < acc + sweep) {
                                    onSelect(if (s.key == selectedKey) null else s.key); break
                                }
                                acc += sweep
                            }
                        }
                    },
            ) {
                val stroke = size.minDimension * 0.18f
                val inset = stroke / 2
                var start = -90f
                for (s in slices) {
                    val sweep = 360f * s.value / total
                    val isSel = selected != null && s.key == selected.key
                    drawArc(
                        color = if (selected == null || isSel) s.color else s.color.copy(alpha = 0.3f),
                        startAngle = start, sweepAngle = max(sweep - 0.8f, 0.5f), useCenter = false,
                        topLeft = Offset(inset, inset), size = Size(size.width - stroke, size.height - stroke),
                        style = Stroke(width = if (isSel) stroke * 1.15f else stroke, cap = StrokeCap.Butt),
                    )
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(selected?.label ?: centerLabel, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(110.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text(Money.compact(selected?.value ?: slices.sumOf { it.value }, currency), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))
        slices.forEach { s ->
            Row(
                Modifier.fillMaxWidth().clickable { onSelect(if (s.key == selectedKey) null else s.key) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ColorDot(s.color)
                Spacer(Modifier.width(8.dp))
                Text(
                    s.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = if (s.key == selectedKey && selectedKey != null) FontWeight.Bold else FontWeight.Normal,
                )
                Text("${Money.percent(s.value, total)}%  ", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Money.format(s.value, currency), fontWeight = FontWeight.Medium)
            }
        }
    }
}

data class BarGroup(val label: String, val values: List<Long>)

/** Grouped vertical bars (e.g. income vs expense per month). Tap a group to select it. */
@Composable
fun GroupedBarChart(
    groups: List<BarGroup>,
    colors: List<Color>,
    currency: String,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val maxV = groups.flatMap { it.values }.maxOrNull()?.coerceAtLeast(1) ?: 1
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val axisColor = MaterialTheme.colorScheme.outlineVariant
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.height(180.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Text(Money.compact(maxV, currency), style = MaterialTheme.typography.labelSmall)
                Text(Money.compact(maxV / 2, currency), style = MaterialTheme.typography.labelSmall)
                Text("0", style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.width(4.dp))
            Canvas(
                Modifier.weight(1f).height(180.dp).pointerInput(groups, rtl) {
                    detectTapGestures { p ->
                        if (groups.isEmpty()) return@detectTapGestures
                        val w = size.width / groups.size
                        var i = (p.x / w).toInt().coerceIn(0, groups.size - 1)
                        if (rtl) i = groups.size - 1 - i
                        onSelect(if (i == selectedIndex) null else i)
                    }
                },
            ) {
                val n = groups.size.coerceAtLeast(1)
                val gw = size.width / n
                val barCount = colors.size
                val bw = gw * 0.7f / barCount
                for (y in 0..2) drawLine(axisColor, Offset(0f, size.height * y / 2f), Offset(size.width, size.height * y / 2f), 1f)
                groups.forEachIndexed { gi, g ->
                    val slot = if (rtl) n - 1 - gi else gi
                    val dim = selectedIndex != null && selectedIndex != gi
                    g.values.forEachIndexed { bi, v ->
                        val h = size.height * v / maxV
                        val x = slot * gw + gw * 0.15f + bi * bw
                        drawRect(
                            colors[bi].copy(alpha = if (dim) 0.3f else 1f),
                            topLeft = Offset(x, size.height - h), size = Size(bw * 0.9f, h),
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 36.dp)) {
            groups.forEachIndexed { i, g ->
                Text(
                    g.label, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, maxLines = 1,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    fontWeight = if (i == selectedIndex) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

/** Simple line chart for a balance series. */
@Composable
fun LineChart(points: List<Long>, labels: List<String>, currency: String, color: Color, modifier: Modifier = Modifier) {
    if (points.isEmpty()) return
    val minV = minOf(points.min(), 0)
    val maxV = max(points.max(), minV + 1)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val zeroColor = MaterialTheme.colorScheme.outlineVariant
    Column(modifier.fillMaxWidth()) {
        Row {
            Column(Modifier.height(160.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Text(Money.compact(maxV, currency), style = MaterialTheme.typography.labelSmall)
                Text(Money.compact(minV, currency), style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.width(4.dp))
            Canvas(Modifier.weight(1f).height(160.dp)) {
                val span = (maxV - minV).toFloat()
                fun x(i: Int): Float {
                    val f = if (points.size == 1) 0.5f else i.toFloat() / (points.size - 1)
                    return (if (rtl) 1 - f else f) * size.width
                }
                fun y(v: Long) = size.height - (v - minV) / span * size.height
                drawLine(zeroColor, Offset(0f, y(0)), Offset(size.width, y(0)), 1f)
                val path = Path()
                points.forEachIndexed { i, v -> if (i == 0) path.moveTo(x(i), y(v)) else path.lineTo(x(i), y(v)) }
                drawPath(path, color, style = Stroke(width = 4f, cap = StrokeCap.Round))
                points.forEachIndexed { i, v -> drawCircle(color, 5f, Offset(x(i), y(v))) }
            }
        }
        if (labels.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(start = 36.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(labels.first(), style = MaterialTheme.typography.labelSmall)
                if (labels.size > 2) Text(labels[labels.size / 2], style = MaterialTheme.typography.labelSmall)
                Text(labels.last(), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
fun Legend(items: List<Pair<String, Color>>) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        items.forEach { (label, color) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                ColorDot(color)
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

