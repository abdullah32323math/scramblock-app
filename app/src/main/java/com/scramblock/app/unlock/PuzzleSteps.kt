package com.scramblock.app.unlock

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.scramblock.app.data.Vault
import com.scramblock.app.ui.components.GhostButton
import com.scramblock.app.ui.components.PrimaryButton
import com.scramblock.app.ui.components.SectionLabel
import com.scramblock.app.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlin.random.Random

/** Saves a list of ints across rotation and process death. */
private val IntListSaver = listSaver<List<Int>, Int>(save = { it }, restore = { it })

/**
 * Stage one: the app picks a hidden arrangement of your password's letters. The tiles start in a
 * different shuffle. Drag them into the hidden arrangement; after each check you learn how many
 * tiles sit in the right place. The hidden arrangement stays the same until you leave the ritual.
 */
@Composable
internal fun TargetStep(password: String, round: Int, rounds: Int, onSolved: () -> Unit, onCancel: () -> Unit) {
    // Chosen once per attempt. Kept through rotation; leaving the ritual makes a new one.
    val puzzle = rememberSaveable(saver = listSaver<Pair<String, List<Int>>, Any>(
        save = { listOf(it.first, ArrayList(it.second)) },
        restore = { @Suppress("UNCHECKED_CAST") (it[0] as String to (it[1] as List<Int>)) },
    )) { newScramble(password) }
    val target = puzzle.first
    var order by rememberSaveable(stateSaver = IntListSaver) { mutableStateOf(puzzle.second) }
    var attempts by rememberSaveable { mutableIntStateOf(0) }
    var cooldown by rememberSaveable { mutableIntStateOf(0) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(cooldown) { if (cooldown > 0) { delay(1000); cooldown-- } }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(24.dp))
        SectionLabel(if (rounds > 1) "Scramble $round of $rounds" else "The scramble")
        Spacer(Modifier.height(8.dp))
        Text("Find the hidden order.", style = MaterialTheme.typography.headlineMedium, color = Palette.Bone, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "Scramblock has hidden a new order of your password's letters. Drag the tiles to guess it, then check. " +
                "Each check tells you how many tiles are in the right place.",
            style = MaterialTheme.typography.bodyLarge, color = Palette.Steel, textAlign = TextAlign.Center
        )
        Spacer(Modifier.weight(1f))
        DragTilePuzzle(password.toList(), order, { order = it }, enabled = cooldown == 0, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(20.dp))
        Text(message ?: " ", color = Palette.Gold, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.weight(1f))
        PrimaryButton("Stay strong", Modifier.fillMaxWidth(), onClick = onCancel)
        Spacer(Modifier.height(12.dp))
        GhostButton(
            if (cooldown > 0) "Wait ${cooldown}s" else "Check", Modifier.fillMaxWidth(),
            enabled = cooldown == 0, color = Palette.Danger
        ) {
            val guess = spell(password, order)
            if (guess == target) onSolved() else {
                attempts++
                val right = rightPlaces(guess, target)
                message = "$right of ${password.length} in the right place. Try ${attempts + 1}."
                cooldown = (2 + attempts).coerceAtMost(10)
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

/**
 * Stage two: [BOX_COUNT] boxes drift around the screen, each with its own colour and mark. Only one is real,
 * and nothing shows which. Type your real password into a box. The real box, and every box's colour and
 * mark, stay the same for the whole round, so trying them one by one always finds it; a wrong box only
 * sends every box somewhere new. Leaving the unlock and starting again picks a new real box.
 */
@Composable
internal fun BoxesStep(round: Int, rounds: Int, onSolved: () -> Unit, onCancel: () -> Unit) {
    val count = BOX_COUNT
    var real by rememberSaveable { mutableIntStateOf(Random.nextInt(count)) }
    val colors by rememberSaveable(stateSaver = IntListSaver) { mutableStateOf(decoyColors.indices.shuffled().take(count)) }
    var shuffleRound by rememberSaveable { mutableIntStateOf(0) }
    var focused by rememberSaveable { mutableStateOf<Int?>(null) }
    var typed by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var cooldown by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(cooldown) { if (cooldown > 0) { delay(1000); cooldown-- } }
    val focusManager = LocalFocusManager.current

    fun reshuffle() {
        shuffleRound++
        focused = null; typed = ""
        focusManager.clearFocus()
    }

    fun submit() {
        if (cooldown > 0) return
        val box = focused
        when {
            box == null -> message = "Tap a box first."
            typed.isEmpty() -> message = "Type your password into the box."
            !Vault.verify(typed) -> { message = "That's not your password."; typed = ""; cooldown = 3 }
            box != real -> { message = "Wrong box. They've all moved, but each keeps its colour and mark."; reshuffle(); cooldown = 2 }
            else -> onSolved()
        }
    }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(24.dp))
        SectionLabel(if (rounds > 1) "Boxes $round of $rounds" else "The boxes")
        Spacer(Modifier.height(8.dp))
        Text("One of these boxes is real.", style = MaterialTheme.typography.headlineMedium, color = Palette.Bone, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(message ?: "Catch a box and type your real password into it.",
            color = if (message != null) Palette.Gold else Palette.Steel,
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp)) {
            DecoyBoxes(
                count = count, colorOrder = colors, round = shuffleRound, focused = focused, typed = typed,
                onFocus = { i -> if (focused != i) { focused = i; typed = "" } },
                onType = { typed = it; message = null },
                onSubmit = ::submit,
            )
        }
        PrimaryButton("Stay strong", Modifier.fillMaxWidth(), onClick = onCancel)
        Spacer(Modifier.height(12.dp))
        GhostButton(if (cooldown > 0) "Wait ${cooldown}s" else "Unlock", Modifier.fillMaxWidth(),
            enabled = typed.isNotEmpty() && cooldown == 0, color = Palette.Danger, onClick = ::submit)
        Spacer(Modifier.height(20.dp))
    }
}

/** How many boxes drift around; one of them is real. */
private const val BOX_COUNT = 10
