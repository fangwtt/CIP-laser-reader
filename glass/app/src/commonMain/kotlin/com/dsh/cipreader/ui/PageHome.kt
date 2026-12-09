package com.dsh.cipreader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dsh.cipreader.core.CipSession
import com.dsh.cipreader.core.Num
import com.dsh.cipreader.core.Ui
import com.kashif_e.backdrop.Backdrop
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

@Composable
fun HomePage(appState: AppState, session: CipSession, backdrop: Backdrop) {
    val intervals = remember { intArrayOf(1, 2, 5, 10) }
    val latest = appState.samples.lastOrNull()

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 采集间隔 chips（默认 2s 存 prefs）
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("采集间隔", fontSize = 12.sp, color = Tokens.TextSecondary)
            intervals.forEach { n ->
                GlassPill(
                    backdrop = backdrop,
                    text = "${n}s",
                    selected = n == appState.intervalSec,
                    onClick = { appState.setInterval(n) }
                )
            }
        }

        // 三张玻璃指标卡
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricCard(
                backdrop = backdrop,
                title = "功率",
                value = latest?.power?.let { Ui.fmt2(it) } ?: "—",
                unit = "%",
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                backdrop = backdrop,
                title = "频率",
                value = latest?.freq?.let { Ui.trimNum(it) } ?: "—",
                unit = "kHz",
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                backdrop = backdrop,
                title = "流水线速度",
                value = latest?.speedMmin?.let { Ui.fmt2(it) } ?: "—",
                unit = "m/min",
                modifier = Modifier.weight(1f)
            )
        }

        // 三条独立曲线：功率% / 频率kHz / 流水线速度m/min
        val latest = appState.samples.lastOrNull()
        TrendCard(
            backdrop = backdrop,
            title = "功率 %",
            latestText = latest?.power?.let { Ui.trimNum(it) } ?: "—",
            color = Tokens.Accent,
            samples = appState.samples,
            intervalSec = appState.intervalSec,
            connected = appState.status == CipSession.ST_CONNECTED,
            fixedMax = 100.0,
            valueOf = { it.power }
        )
        TrendCard(
            backdrop = backdrop,
            title = "频率 kHz",
            latestText = latest?.freq?.let { Ui.trimNum(it) } ?: "—",
            color = Tokens.Warn,
            samples = appState.samples,
            intervalSec = appState.intervalSec,
            connected = appState.status == CipSession.ST_CONNECTED,
            fixedMax = null,
            valueOf = { it.freq }
        )
        TrendCard(
            backdrop = backdrop,
            title = "流水线速度 m/min",
            latestText = latest?.speedMmin?.let { Ui.fmt2(it) } ?: "—",
            color = Tokens.Ok,
            samples = appState.samples,
            intervalSec = appState.intervalSec,
            connected = appState.status == CipSession.ST_CONNECTED,
            fixedMax = null,
            valueOf = { it.speedMmin }
        )

        Box(Modifier.height(8.dp))
    }
}

@Composable
private fun MetricCard(
    backdrop: Backdrop,
    title: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier
) {
    GlassCard(backdrop = backdrop, modifier = modifier, title = title) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Tokens.TextPrimary,
                maxLines = 1
            )
            Text(
                unit,
                fontSize = 10.sp,
                color = Tokens.TextSecondary,
                modifier = Modifier.padding(start = 3.dp, bottom = 2.dp)
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(10.dp)) {
            drawCircle(
                color = color,
                radius = size.minDimension / 2f,
                center = Offset(size.width / 2f, size.height / 2f)
            )
        }
        Text(label, fontSize = 11.sp, color = Tokens.TextSecondary)
    }
}

/**
 * 双线趋势图：功率% 左轴 0-100，速度右轴自动量程，mm:ss 时间轴。
 */
@Composable
private fun TrendCard(
    backdrop: Backdrop,
    title: String,
    latestText: String,
    color: Color,
    samples: List<Sample>,
    intervalSec: Int,
    connected: Boolean,
    fixedMax: Double?,
    valueOf: (Sample) -> Double?,
) {
    GlassCard(backdrop = backdrop, title = title, subtitle = "最新 $latestText · ${intervalSec}s/点 · 180 点") {
        TrendCanvas(
            samples = samples,
            intervalSec = intervalSec,
            connected = connected,
            color = color,
            fixedMax = fixedMax,
            valueOf = valueOf,
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .padding(top = 4.dp)
        )
    }
}

@Composable
private fun TrendCanvas(
    samples: List<Sample>,
    intervalSec: Int,
    connected: Boolean,
    color: Color,
    fixedMax: Double?,
    valueOf: (Sample) -> Double?,
    modifier: Modifier = Modifier
) {
    val gridColor = Color(0xFFD9E7F6)
    val labelColor = Tokens.TextMuted
    val textMeasurer = rememberTextMeasurer()
    val axisStyle = TextStyle(fontSize = 9.sp, color = labelColor)

    Canvas(modifier) {
        val padLeft = 34.dp.toPx()
        val padRight = 10.dp.toPx()
        val padTop = 8.dp.toPx()
        val padBottom = 16.dp.toPx()
        val chartW = size.width - padLeft - padRight
        val chartH = size.height - padTop - padBottom

        fun xOf(i: Int): Float {
            val n = samples.size
            val step = if (n > 1) chartW / (n - 1) else chartW
            return padLeft + i * step
        }

        // 量程
        val values = samples.mapNotNull(valueOf)
        var vMin: Double
        var vMax: Double
        if (fixedMax != null) {
            vMin = 0.0
            vMax = fixedMax
        } else {
            vMin = values.minOrNull() ?: 0.0
            vMax = values.maxOrNull() ?: 1.0
            if (vMax - vMin < 0.001) vMax = vMin + 1.0
            val padV = (vMax - vMin) * 0.1
            vMin = max(0.0, vMin - padV)
            vMax = vMax + padV
        }

        fun yOf(v: Double): Float =
            padTop + (chartH * (1f - ((v - vMin) / (vMax - vMin)).toFloat()))

        // 网格 + 左轴刻度
        val ticks = if (fixedMax != null) 4 else 3
        for (g in 0..ticks) {
            val v = vMin + (vMax - vMin) * g / ticks
            val y = yOf(v)
            drawLine(gridColor, Offset(padLeft, y), Offset(padLeft + chartW, y), 1.dp.toPx())
            val label = if (v >= 100.0) {
                // 原 String.format("%.0f") 语义
                if (abs(v) < 1e12) v.roundToLong().toString() else Num.fmt(v, 0)
            } else Num.fmt(v, 1)
            val measured = textMeasurer.measure(label, axisStyle)
            drawText(
                textMeasurer,
                label,
                Offset(padLeft - measured.size.width - 4.dp.toPx(), y - measured.size.height / 2f),
                axisStyle
            )
        }

        // 时间轴（mm:ss）：右端为当前，向左回溯
        for (g in 0..2) {
            val frac = 1f - g / 2f
            val x = padLeft + chartW * frac
            val deltaSec = ((1f - frac) * samples.size * intervalSec).toInt()
            val label = mmssLabel(deltaSec.coerceAtLeast(0))
            val measured = textMeasurer.measure(label, axisStyle)
            drawText(
                textMeasurer,
                label,
                Offset(x - measured.size.width / 2f, size.height - measured.size.height + 2.dp.toPx()),
                axisStyle
            )
        }

        // 折线
        val pts = values
        if (pts.isNotEmpty()) {
            val path = Path()
            var started = false
            for (i in samples.indices) {
                val v = valueOf(samples[i]) ?: continue
                val x = xOf(i)
                val y = yOf(v)
                if (!started) {
                    path.moveTo(x, y)
                    started = true
                } else {
                    path.lineTo(x, y)
                }
            }
            drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        }

        // 空态提示
        if (!connected || samples.size < 2) {
            val hint = if (!connected) "未连接，暂停采集" else "采集中…"
            val hintStyle = TextStyle(fontSize = 12.sp, color = Tokens.TextMuted)
            val measured = textMeasurer.measure(hint, hintStyle)
            drawText(
                textMeasurer,
                hint,
                Offset(
                    padLeft + (chartW - measured.size.width) / 2f,
                    padTop + (chartH - measured.size.height) / 2f
                ),
                hintStyle
            )
        }
    }
}

/** mm:ss 时间轴标签：0:00 / -1:00 / -2:00。 */
private fun mmssLabel(deltaSec: Int): String {
    val m = deltaSec / 60
    val s = deltaSec % 60
    return if (deltaSec == 0) "0:00" else "-$m:${s.toString().padStart(2, '0')}"
}
