package com.scramblock.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.scramblock.app.ui.theme.Palette
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The Scramblock mark: a padlock whose body is four tiles, one knocked out of place. */
@Composable
fun LogoMark(size: Dp, modifier: Modifier = Modifier, tint: Color = Palette.Gold) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 108f
        fun r(x1: Float, y1: Float, x2: Float, y2: Float, c: Color) = drawRoundRect(
            color = c, topLeft = Offset(x1 * u, y1 * u), size = Size((x2 - x1) * u, (y2 - y1) * u),
            cornerRadius = CornerRadius(3f * u)
        )
        val shackle = Path().apply {
            moveTo(41f * u, 52f * u); lineTo(41f * u, 42f * u)
            arcTo(androidx.compose.ui.geometry.Rect(41f * u, 29f * u, 67f * u, 55f * u), 180f, 180f, false)
            lineTo(67f * u, 52f * u)
        }
        drawPath(shackle, tint, style = Stroke(width = 7f * u, cap = StrokeCap.Round))
        r(36.5f, 50f, 52.5f, 63f, tint)
        r(55.5f, 50f, 71.5f, 63f, tint.copy(alpha = 0.85f))
        r(36.5f, 66f, 52.5f, 79f, tint.copy(alpha = 0.7f))
        rotate(14f, pivot = Offset(64.5f * u, 73.5f * u)) { r(57f, 67f, 72f, 80f, Palette.Bone) }
    }
}

/** Quiet geometric backdrop: a soft gold glow and faint hexagon lines. No figures, only shapes. */
@Composable
fun Backdrop(modifier: Modifier = Modifier, glow: Color = Palette.Gold, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(Palette.Obsidian)) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(listOf(glow.copy(alpha = 0.10f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.18f), radius = size.width * 0.9f),
                radius = size.width * 0.9f, center = Offset(size.width * 0.5f, size.height * 0.18f)
            )
            val c = Offset(size.width * 0.5f, size.height * 0.18f)
            for (i in 1..4) {
                drawPath(hexPath(c, size.width * 0.22f * i), glow.copy(alpha = 0.05f - i * 0.008f), style = Stroke(1.2f))
            }
        }
        content()
    }
}

fun hexPath(center: Offset, radius: Float, rotationDeg: Float = -90f): Path = Path().apply {
    for (i in 0 until 6) {
        val a = Math.toRadians((60.0 * i + rotationDeg))
        val p = Offset(center.x + radius * cos(a).toFloat(), center.y + radius * sin(a).toFloat())
        if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
    }
    close()
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = Palette.Gold) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = color, modifier = modifier)
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(20.dp),
    border: Color = Palette.Line,
    background: Color = Palette.Graphite,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .clip(shape)
            .background(background)
            .border(1.dp, border, shape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(padding),
        content = content
    )
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled,
        modifier = modifier.height(58.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Palette.Gold, contentColor = Palette.Obsidian,
            disabledContainerColor = Palette.SlateHigh, disabledContentColor = Palette.SteelDim
        )
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)) }
        Text(text.uppercase(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black)
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = Palette.Bone, icon: ImageVector? = null, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick, enabled = enabled,
        modifier = modifier.height(54.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (enabled) color.copy(alpha = 0.35f) else Palette.Line),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color, disabledContentColor = Palette.SteelDim)
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text.uppercase(), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun DangerButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled,
        modifier = modifier.height(58.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Palette.Danger, contentColor = Palette.Bone,
            disabledContainerColor = Palette.SlateHigh, disabledContentColor = Palette.SteelDim
        )
    ) { Text(text.uppercase(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black) }
}

/** A thick ring that empties as the session runs down. */
@Composable
fun ProgressRing(progress: Float, size: Dp, modifier: Modifier = Modifier, stroke: Dp = 14.dp,
                 color: Color = Palette.Gold, track: Color = Palette.Slate, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val d = min(this.size.width, this.size.height) - s
            val tl = Offset((this.size.width - d) / 2, (this.size.height - d) / 2)
            drawArc(track, 0f, 360f, false, tl, Size(d, d), style = Stroke(s))
            // Tick marks give it an instrument feel.
            val c = Offset(this.size.width / 2, this.size.height / 2)
            for (i in 0 until 60) {
                val a = Math.toRadians(i * 6.0 - 90)
                val r1 = d / 2 - s * 1.2f
                val r2 = r1 - if (i % 5 == 0) 10f else 4f
                drawLine(Palette.Line, Offset(c.x + r1 * cos(a).toFloat(), c.y + r1 * sin(a).toFloat()),
                    Offset(c.x + r2 * cos(a).toFloat(), c.y + r2 * sin(a).toFloat()), strokeWidth = 2f)
            }
            drawArc(
                Brush.sweepGradient(listOf(Palette.GoldDeep, color, Palette.GoldDeep), center = c),
                -90f, 360f * progress.coerceIn(0f, 1f), false, tl, Size(d, d), style = Stroke(s, cap = StrokeCap.Round)
            )
        }
        content()
    }
}

/** Red warning triangle with an exclamation bar, drawn as geometry. */
@Composable
fun DangerSign(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val tri = Path().apply { moveTo(w / 2, h * 0.06f); lineTo(w * 0.96f, h * 0.9f); lineTo(w * 0.04f, h * 0.9f); close() }
        drawPath(tri, Palette.Danger.copy(alpha = 0.16f))
        drawPath(tri, Palette.Danger, style = Stroke(w * 0.06f, join = StrokeJoin.Round))
        drawLine(Palette.Danger, Offset(w / 2, h * 0.34f), Offset(w / 2, h * 0.62f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
        drawCircle(Palette.Danger, radius = w * 0.05f, center = Offset(w / 2, h * 0.75f))
    }
}

@Composable
fun StatTile(value: String, label: String, modifier: Modifier = Modifier, accent: Color = Palette.Bone) {
    Panel(modifier, padding = PaddingValues(horizontal = 16.dp, vertical = 18.dp)) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = accent)
        Spacer(Modifier.height(4.dp))
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Palette.Steel)
    }
}

@Composable
fun ToggleRow(title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (enabled) Palette.Bone else Palette.SteelDim)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Palette.Steel)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, onCheckedChange = onChange, enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Palette.Obsidian, checkedTrackColor = Palette.Gold,
                uncheckedThumbColor = Palette.Steel, uncheckedTrackColor = Palette.Slate, uncheckedBorderColor = Palette.Line
            )
        )
    }
}

@Composable
fun ChoiceChip(text: String, selected: Boolean, modifier: Modifier = Modifier, compact: Boolean = false, maxLines: Int = 1, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (selected) Palette.Gold else Palette.Slate)
            .border(1.dp, if (selected) Palette.Gold else Palette.Line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 4.dp else 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            color = if (selected) Palette.Obsidian else Palette.Bone, textAlign = TextAlign.Center, maxLines = maxLines,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

@Composable
fun ScreenHeader(eyebrow: String, title: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel(eyebrow)
        Text(title, style = MaterialTheme.typography.headlineLarge, color = Palette.Bone)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = Palette.Steel)
    }
}
