package com.scramblock.app.unlock

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.scramblock.app.ui.components.NoPasteZone
import com.scramblock.app.ui.components.typedByHand
import com.scramblock.app.ui.theme.Palette
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/** The characters of [order] read out in sequence. */
fun spell(chars: String, order: List<Int>): String = order.map { chars[it] }.joinToString("")

/** How many positions of [guess] already match [target]. */
fun rightPlaces(guess: String, target: String): Int = guess.zip(target).count { (a, b) -> a == b }

/**
 * A new puzzle for [password]: a hidden target arrangement of its characters, and the scrambled
 * order the tiles start in. Both differ from the real password, and from each other, whenever the
 * characters allow it (a password like "aaa" has only one arrangement).
 */
fun newScramble(password: String, random: Random = Random.Default): Pair<String, List<Int>> {
    fun arrangement() = password.indices.shuffled(random)
    var target = spell(password, arrangement())
    repeat(200) { if (target != password) return@repeat; target = spell(password, arrangement()) }
    var shown = arrangement()
    repeat(200) {
        val sp = spell(password, shown)
        if (sp != target && sp != password) return target to shown
        shown = arrangement()
    }
    // Few distinct arrangements exist: at least avoid showing the answer.
    repeat(200) {
        if (spell(password, shown) != target) return target to shown
        shown = arrangement()
    }
    return target to shown
}

/**
 * Letter tiles the user drags into a new order. Tiles slide out of the way while one is dragged.
 * Up to 7 tiles per row, so 14 characters fit in two rows on any phone.
 */
@Composable
fun DragTilePuzzle(
    chars: List<Char>,
    order: List<Int>,
    onOrderChange: (List<Int>) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val n = chars.size
        val cols = min(n, 7)
        val rows = ceil(n / cols.toFloat()).toInt()
        val gap = 8.dp
        val tile = ((maxWidth - gap * (cols - 1)) / cols).coerceAtMost(54.dp)
        val tilePx = with(density) { tile.toPx() }
        val gapPx = with(density) { gap.toPx() }
        val rowWidthPx = cols * tilePx + (cols - 1) * gapPx
        val startX = (with(density) { maxWidth.toPx() } - rowWidthPx) / 2f
        val totalH = tile * rows + gap * (rows - 1)

        fun slot(i: Int): Offset {
            val r = i / cols; val c = i % cols
            // Center a shorter last row.
            val inRow = if (r == rows - 1) n - r * cols else cols
            val rowStart = startX + (rowWidthPx - (inRow * tilePx + (inRow - 1) * gapPx)) / 2f
            return Offset(rowStart + c * (tilePx + gapPx), r * (tilePx + gapPx))
        }
        fun nearest(p: Offset): Int {
            var best = 0; var bestD = Float.MAX_VALUE
            for (i in 0 until n) { val d = (slot(i) - p).getDistanceSquared(); if (d < bestD) { bestD = d; best = i } }
            return best
        }

        var current by remember(chars) { mutableStateOf(order) }
        LaunchedEffect(order) { current = order }
        var dragging by remember { mutableStateOf<Int?>(null) }
        var dragPos by remember { mutableStateOf(Offset.Zero) }

        Box(Modifier.size(maxWidth, totalH)) {
            for (id in chars.indices) {
                val idx = current.indexOf(id)
                val base = slot(idx)
                val animated by animateIntOffsetAsState(
                    IntOffset(base.x.roundToInt(), base.y.roundToInt()),
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow), label = "tile"
                )
                val isDragging = dragging == id
                val pos = if (isDragging) IntOffset(dragPos.x.roundToInt(), dragPos.y.roundToInt()) else animated
                Box(
                    Modifier
                        .offset { pos }
                        .zIndex(if (isDragging) 2f else 0f)
                        .size(tile)
                        .shadow(if (isDragging) 16.dp else 0.dp, RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isDragging) Palette.Gold else Palette.SlateHigh)
                        .border(1.dp, if (isDragging) Palette.Gold else Palette.Line, RoundedCornerShape(12.dp))
                        .pointerInput(id, enabled, tilePx) {
                            if (!enabled) return@pointerInput
                            detectDragGestures(
                                onDragStart = {
                                    dragging = id
                                    dragPos = slot(current.indexOf(id))
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragPos += amount
                                    val from = current.indexOf(id)
                                    val to = nearest(dragPos)
                                    if (to != from) {
                                        val m = current.toMutableList(); m.removeAt(from); m.add(to, id)
                                        current = m
                                    }
                                },
                                onDragEnd = { dragging = null; onOrderChange(current) },
                                onDragCancel = { dragging = null; onOrderChange(current) },
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        chars[id].toString(),
                        color = if (isDragging) Palette.Obsidian else Palette.Bone,
                        fontSize = (tile.value * 0.46f).sp,
                        fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

/** Colours for the decoy boxes. Each round they are dealt out again, so a colour tells you nothing. */
val decoyColors = listOf(
    Palette.Gold, Palette.Calm, Palette.Danger, Palette.Success,
    androidx.compose.ui.graphics.Color(0xFF8FA8FF), androidx.compose.ui.graphics.Color(0xFFC792EA),
    androidx.compose.ui.graphics.Color(0xFFFF9F43), androidx.compose.ui.graphics.Color(0xFFFF7AB6),
    Palette.Bone, androidx.compose.ui.graphics.Color(0xFFB8C46A),
)

/** A simple mark per colour, so boxes can be told apart without relying on colour alone. */
val decoyMarks = listOf("●", "▲", "■", "◆", "★", "✚", "▼", "♦", "○", "◼")

/**
 * Several coloured text boxes drifting around the area, each with its own mark. Each takes typing;
 * the caller decides which one is real. A box holds still only while it is being typed in.
 *
 * @param colorOrder which colour and mark each box wears, indexes into [decoyColors] and [decoyMarks].
 * @param round changes whenever the boxes should jump to fresh places.
 */
@Composable
fun DecoyBoxes(
    count: Int,
    colorOrder: List<Int>,
    round: Int,
    focused: Int?,
    typed: String,
    onFocus: (Int) -> Unit,
    onType: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NoPasteZone { BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val boxW = 140.dp
        val boxH = 58.dp
        val maxX = with(density) { (maxWidth - boxW).toPx().coerceAtLeast(0f) }
        val maxY = with(density) { (maxHeight - boxH).toPx().coerceAtLeast(0f) }
        for (i in 0 until count) {
            val pos = remember(round, i) {
                Animatable(Offset(Random.nextFloat() * maxX, Random.nextFloat() * maxY), Offset.VectorConverter)
            }
            val still = focused == i
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            LaunchedEffect(round, i, still, maxX, maxY, lifecycle) {
                if (still) return@LaunchedEffect
                // Moves only while the screen is visible: closing Scramblock or turning the screen off stops it.
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while (true) {
                        pos.animateTo(Offset(Random.nextFloat() * maxX, Random.nextFloat() * maxY), tween(durationMillis = 450))
                        delay(500L + Random.nextLong(500))
                    }
                }
            }
            val look = colorOrder.getOrElse(i) { i } % decoyColors.size
            val color = decoyColors[look]
            OutlinedTextField(
                value = if (still) typed else "",
                // One character at a time only: no pasting, autofill or clipboard suggestions.
                onValueChange = { new -> if (still && typedByHand(typed, new)) onType(new.filter { c -> c.isLetterOrDigit() }.take(14)) },
                singleLine = true,
                placeholder = { Text("Type", color = color.copy(alpha = 0.7f)) },
                leadingIcon = { Text(decoyMarks[look % decoyMarks.size], color = color, fontSize = 18.sp) },
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Palette.Bone, letterSpacing = 2.sp
                ),
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password, capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false, imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = color, unfocusedBorderColor = color.copy(alpha = 0.8f),
                    focusedContainerColor = color.copy(alpha = 0.16f), unfocusedContainerColor = color.copy(alpha = 0.10f),
                    cursorColor = color
                ),
                modifier = Modifier
                    .offset { IntOffset(pos.value.x.roundToInt(), pos.value.y.roundToInt()) }
                    .zIndex(if (still) 2f else 0f)
                    .width(boxW)
                    .onFocusChanged { if (it.isFocused) onFocus(i) }
            )
        }
    }
}
}
