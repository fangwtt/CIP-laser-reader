package com.dsh.cipreader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.kashif_e.backdrop.Backdrop
import com.kashif_e.backdrop.drawBackdrop
import com.kashif_e.backdrop.effects.blur
import com.kashif_e.backdrop.effects.lens
import com.kashif_e.backdrop.effects.vibrancy
import com.kashif_e.backdrop.highlight.Highlight
import com.kashif_e.backdrop.shadow.Shadow

/**
 * 玻璃组件库：全部基于 backdrop 的 drawBackdrop 液态玻璃效果。
 */

@Composable
fun GlassSurface(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    fill: Color = Tokens.GlassFill,
    blurPx: Float = 10f,
    highlight: Highlight? = Highlight.Default.copy(width = 1.dp, alpha = 0.6f),
    shadow: Shadow? = Shadow(radius = 16.dp, color = Color(0xFF0A1E3C).copy(alpha = 0.10f)),
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier
            .clip(shape)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur(blurPx)
                    lens(blurPx * 2f, blurPx * 2.6f)
                },
                highlight = { highlight },
                shadow = { shadow },
                onDrawSurface = { drawRect(fill) }
            ),
        content = content
    )
}

/** 玻璃卡片（分组卡/指标卡通用）。 */
@Composable
fun GlassCard(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    GlassSurface(backdrop, modifier = modifier) {
        Column(Modifier.padding(14.dp)) {
            if (title != null) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Tokens.TextPrimary
                    )
                    if (subtitle != null) {
                        Text(subtitle, fontSize = 10.sp, color = Tokens.TextMuted)
                    }
                }
                Box(Modifier.heightIn(min = 8.dp))
            }
            content()
        }
    }
}

/** 玻璃胶囊（状态/选择 chips）。 */
@Composable
fun GlassPill(
    backdrop: Backdrop,
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    fill: Color? = null,
    textColor: Color = Tokens.TextPrimary,
    dot: Color? = null,
    onClick: (() -> Unit)? = null
) {
    val baseFill = fill
        ?: if (selected) Tokens.AccentSoft.copy(alpha = 0.85f)
        else Tokens.GlassFillLight
    val baseText = if (selected) Tokens.AccentDark else textColor
    val baseModifier = modifier
        .heightIn(min = 32.dp)
        .padding(end = 0.dp)
    val clickableModifier = if (onClick != null && enabled) {
        baseModifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        )
    } else baseModifier
    GlassSurface(
        backdrop = backdrop,
        modifier = clickableModifier,
        shape = RoundedCornerShape(100.dp),
        fill = if (enabled) baseFill else Tokens.GlassFillLight.copy(alpha = 0.5f),
        blurPx = 4f,
        highlight = Highlight.Default.copy(width = 0.8.dp, alpha = if (selected) 0.9f else 0.5f),
        shadow = Shadow(radius = 8.dp, color = Color(0xFF0A1E3C).copy(alpha = 0.08f))
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (dot != null) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dot)
                )
            }
            Text(
                text,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) baseText else Tokens.TextMuted
            )
        }
    }
}

/** 玻璃主按钮。 */
@Composable
fun GlassButton(
    backdrop: Backdrop,
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true,
    fill: Color? = null,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val base = fill ?: if (primary) Tokens.Accent.copy(alpha = if (enabled) 0.95f else 0.45f)
    else Tokens.GlassFillLight.copy(alpha = if (enabled) 0.95f else 0.5f)
    Box(
        modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(base.copy(alpha = if (pressed) base.alpha * 0.82f else base.alpha))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            color = if (fill != null || primary) Color.White
            else if (enabled) Tokens.TextPrimary else Tokens.TextMuted,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

/** 玻璃弹窗（编辑写单地址等）。 */
@Composable
fun GlassDialog(
    backdrop: Backdrop,
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            fill = Color.White.copy(alpha = 0.96f),
            blurPx = 16f,
            highlight = Highlight.Default.copy(width = 1.dp, alpha = 0.9f),
            shadow = Shadow(radius = 32.dp, color = Color(0xFF0A1E3C).copy(alpha = 0.25f))
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(
                    title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = Tokens.TextPrimary
                )
                Box(Modifier.heightIn(min = 12.dp))
                content()
            }
        }
    }
}

/** 字段行（名称+地址+值+单位）。 */
@Composable
fun FieldRow(
    name: String,
    address: String,
    valueText: String,
    unit: String,
    modifier: Modifier = Modifier,
    dirty: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val baseModifier = modifier.fillMaxWidth()
    val rowModifier = if (onClick != null) {
        baseModifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        )
    } else baseModifier
    Row(
        rowModifier.padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, fontSize = 13.sp, color = Tokens.TextPrimary)
                if (dirty) {
                    Box(Modifier.padding(start = 5.dp)) {
                        Text("●", fontSize = 9.sp, color = Tokens.Warn)
                    }
                }
            }
            Text(
                address,
                fontSize = 10.sp,
                color = Tokens.TextMuted
            )
        }
        Text(
            valueText,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (dirty) Tokens.AccentDark else Tokens.TextPrimary
        )
        Text(
            " " + unit,
            fontSize = 10.sp,
            color = Tokens.TextSecondary
        )
    }
}
