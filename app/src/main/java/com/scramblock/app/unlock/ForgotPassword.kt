package com.scramblock.app.unlock

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.scramblock.app.data.Store
import com.scramblock.app.data.TrustedClock
import com.scramblock.app.ui.components.Backdrop
import com.scramblock.app.ui.components.DangerButton
import com.scramblock.app.ui.components.DangerSign
import com.scramblock.app.ui.components.GhostButton
import com.scramblock.app.ui.components.NoPasteZone
import com.scramblock.app.ui.components.typedByHand
import com.scramblock.app.ui.components.Panel
import com.scramblock.app.ui.components.PrimaryButton
import com.scramblock.app.ui.components.ScreenHeader
import com.scramblock.app.ui.components.SectionLabel
import com.scramblock.app.ui.components.formatClock
import com.scramblock.app.ui.components.formatLocalTime
import com.scramblock.app.ui.components.rememberTrustedNow
import com.scramblock.app.ui.screens.PasswordSetup
import com.scramblock.app.ui.theme.Palette

/** Words of the nonsense passage typed before a long reset. */
const val RESET_TEXT_WORDS = 60

private val loremWords = listOf(
    "lorem", "ipsum", "dolor", "amet", "consectetur", "adipiscing", "elit", "sed", "eiusmod", "tempor",
    "incididunt", "labore", "dolore", "magna", "aliqua", "veniam", "quis", "nostrud", "exercitation", "ullamco",
    "laboris", "nisi", "aliquip", "commodo", "consequat", "aute", "irure", "reprehenderit", "voluptate", "velit",
    "esse", "cillum", "fugiat", "nulla", "pariatur", "excepteur", "sint", "occaecat", "cupidatat", "proident",
    "sunt", "culpa", "officia", "deserunt", "mollit", "anim", "laborum", "pellentesque", "habitant", "tristique",
    "senectus", "netus", "malesuada", "fames", "turpis", "egestas", "vestibulum", "tortor", "quam", "feugiat",
    "vitae", "ultricies", "eget", "tempus", "semper", "lacinia", "phasellus", "gravida", "faucibus", "scelerisque",
    "eleifend", "donec", "pretium", "vulputate", "sapien", "nec", "sagittis", "aliquam", "viverra", "suspendisse",
)

/**
 * A fresh passage of lorem-style nonsense, different every attempt so it can't be learned.
 * Odd capitals and punctuation make it slow to type on purpose.
 */
fun newResetText(words: Int = RESET_TEXT_WORDS, random: kotlin.random.Random = kotlin.random.Random.Default): String {
    val marks = listOf(",", ";", ":", ".")
    return buildString {
        for (i in 0 until words) {
            var w = loremWords[random.nextInt(loremWords.size)]
            // Capitalise a random letter in about a third of the words.
            if (random.nextInt(3) == 0) {
                val k = random.nextInt(w.length)
                w = w.substring(0, k) + w[k].uppercaseChar() + w.substring(k + 1)
            }
            if (i == 0) w = w.replaceFirstChar { it.uppercaseChar() }
            append(w)
            if (i == words - 1) append(".")
            else {
                if (random.nextInt(4) == 0) append(marks[random.nextInt(marks.size)])
                append(' ')
            }
        }
    }
}

private enum class ResetStep { Choose, EasyConfirm, Warning, Breathing, Waiting, Pledge, NewPassword }

/**
 * Forgot password. Two ways:
 * - Easy: 1 per rolling 30 days ([Store.EASY_RESETS_PER_MONTH]). Confirm once, set a new password.
 * - Long: any time. Warning, 45 s of breathing, a [Store.RESET_WAIT_MS] wait that survives restarts and clock changes,
 *   typing a fresh [newResetText] passage by hand, then a new password.
 * A new password never ends a running session.
 */
@Composable
fun ForgotPasswordFlow(onClose: (changed: Boolean) -> Unit) {
    val state by Store.state.collectAsState()
    val initial = if (state.resetWaitStart != null) ResetStep.Waiting else ResetStep.Choose
    var step by rememberSaveable { mutableStateOf(initial) }
    var easy by rememberSaveable { mutableStateOf(false) }
    BackHandler { onClose(false) }

    Backdrop(glow = if (step == ResetStep.NewPassword) Palette.Gold else Palette.Danger) {
        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 24.dp)) {
            when (step) {
                ResetStep.Choose -> ChooseStep(
                    onEasy = { easy = true; step = ResetStep.EasyConfirm },
                    onLong = { easy = false; step = ResetStep.Warning },
                    onCancel = { onClose(false) },
                )
                ResetStep.EasyConfirm -> EasyConfirmStep(onContinue = { step = ResetStep.NewPassword }, onCancel = { onClose(false) })
                ResetStep.Warning -> ResetWarningStep(onContinue = { step = ResetStep.Breathing }, onCancel = { onClose(false) })
                ResetStep.Breathing -> BreathingStep(onDone = {
                    Store.update { it.copy(resetWaitStart = TrustedClock.now()) }
                    step = ResetStep.Waiting
                }, onCancel = { onClose(false) })
                ResetStep.Waiting -> WaitingStep(
                    onReady = { step = ResetStep.Pledge },
                    onCancelRequest = { Store.update { it.copy(resetWaitStart = null) }; onClose(false) },
                    onLater = { onClose(false) },
                )
                ResetStep.Pledge -> PledgeStep(onDone = { step = ResetStep.NewPassword }, onLater = { onClose(false) })
                ResetStep.NewPassword -> PasswordSetup(
                    eyebrow = "Forgot password", title = "Forge a new key.",
                    onDone = {
                        val now = TrustedClock.now()
                        Store.update { s ->
                            if (easy) s.copy(easyResetLog = (s.easyResetLog + now).filter { it > now - 31L * 24 * 3600 * 1000 })
                            else s.copy(resetWaitStart = null)
                        }
                        onClose(true)
                    },
                )
            }
        }
    }
}

@Composable
private fun ChooseStep(onEasy: () -> Unit, onLong: () -> Unit, onCancel: () -> Unit) {
    val left = Store.easyResetsLeft()
    val inSession = Store.activeSession() != null
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(32.dp))
        ScreenHeader("Forgot password", "Set a new key.",
            subtitle = "A new password never ends a session. " +
                (if (inSession) "Your current session keeps running, and breaking it still takes the full scramble." else ""))
        Spacer(Modifier.height(24.dp))
        Panel(Modifier.fillMaxWidth()) {
            Text("Quick reset", style = MaterialTheme.typography.titleLarge, color = Palette.Bone)
            Spacer(Modifier.height(4.dp))
            Text("Confirm once and set a new password. You get 1 every 30 days" + (if (left > 0) ", and it's available now." else ", and you've used it."),
                style = MaterialTheme.typography.bodyMedium, color = Palette.Steel)
            if (left == 0) Store.nextEasyResetAt()?.let {
                Text("Next one returns ${formatLocalTime(it - TrustedClock.now() + System.currentTimeMillis())}.",
                    style = MaterialTheme.typography.bodyMedium, color = Palette.SteelDim)
            }
            Spacer(Modifier.height(12.dp))
            GhostButton("Use a quick reset", Modifier.fillMaxWidth(), enabled = left > 0, color = Palette.Gold, onClick = onEasy)
        }
        Spacer(Modifier.height(12.dp))
        Panel(Modifier.fillMaxWidth()) {
            Text("Long reset", style = MaterialTheme.typography.titleLarge, color = Palette.Bone)
            Spacer(Modifier.height(4.dp))
            Text("Always available. A warning, 45 seconds of breathing, a ${Store.resetWaitLabel} wait, then a passage you type out by hand.",
                style = MaterialTheme.typography.bodyMedium, color = Palette.Steel)
            Spacer(Modifier.height(12.dp))
            GhostButton("Start the long reset", Modifier.fillMaxWidth(), color = Palette.Danger, onClick = onLong)
        }
        Spacer(Modifier.height(24.dp))
        PrimaryButton("I remember it", Modifier.fillMaxWidth(), onClick = onCancel)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun EasyConfirmStep(onContinue: () -> Unit, onCancel: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Text("Use a quick reset?", style = MaterialTheme.typography.displayMedium, color = Palette.Bone, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Text("This uses your one quick reset for the next 30 days. Any running session stays locked.",
            style = MaterialTheme.typography.bodyLarge, color = Palette.Steel, textAlign = TextAlign.Center)
        Spacer(Modifier.weight(1f))
        PrimaryButton("Not now", Modifier.fillMaxWidth(), onClick = onCancel)
        Spacer(Modifier.height(12.dp))
        DangerButton("Yes, reset it", Modifier.fillMaxWidth(), onClick = onContinue)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun ResetWarningStep(onContinue: () -> Unit, onCancel: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(0.6f))
        DangerSign(112.dp)
        Spacer(Modifier.height(28.dp))
        SectionLabel("Warning", color = Palette.Danger)
        Spacer(Modifier.height(10.dp))
        Text("Resetting your password is slow on purpose.", style = MaterialTheme.typography.headlineLarge,
            color = Palette.Bone, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        Text("You will breathe for 45 seconds, wait ${Store.resetWaitPlain}, and type a passage of nonsense words by hand without a single mistake. " +
            "If you only want out of a session, this won't help: the session keeps running.",
            style = MaterialTheme.typography.bodyLarge, color = Palette.Steel, textAlign = TextAlign.Center)
        Spacer(Modifier.weight(1f))
        PrimaryButton("Never mind", Modifier.fillMaxWidth(), onClick = onCancel)
        Spacer(Modifier.height(12.dp))
        GhostButton("I really forgot it", Modifier.fillMaxWidth(), color = Palette.Danger, onClick = onContinue)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun WaitingStep(onReady: () -> Unit, onCancelRequest: () -> Unit, onLater: () -> Unit) {
    val now by rememberTrustedNow()
    val start = Store.current.resetWaitStart ?: now
    val left = (start + Store.RESET_WAIT_MS - now).coerceAtLeast(0)
    val ready = left == 0L
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        SectionLabel(if (ready) "Ready" else "Waiting", color = Palette.Calm)
        Spacer(Modifier.height(12.dp))
        Text(if (ready) "00:00" else formatClock(left), style = MaterialTheme.typography.displayLarge, color = Palette.Gold)
        Spacer(Modifier.height(12.dp))
        Text(
            if (ready) "The wait is over. One last step: type a passage by hand."
            else "You can close Scramblock. The wait keeps going, even if you restart the phone or change the clock.",
            style = MaterialTheme.typography.bodyLarge, color = Palette.Steel, textAlign = TextAlign.Center
        )
        Spacer(Modifier.weight(1f))
        if (ready) PrimaryButton("Continue", Modifier.fillMaxWidth(), onClick = onReady)
        else PrimaryButton("Close for now", Modifier.fillMaxWidth(), onClick = onLater)
        Spacer(Modifier.height(12.dp))
        GhostButton("Cancel the reset", Modifier.fillMaxWidth(), color = Palette.Steel, onClick = onCancelRequest)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun PledgeStep(onDone: () -> Unit, onLater: () -> Unit) {
    // A new passage each time this step opens. Kept through rotation.
    val passage = rememberSaveable { newResetText() }
    var typed by rememberSaveable { mutableStateOf("") }
    var refused by remember { mutableStateOf(false) }
    // Count how much of the passage is typed correctly so far.
    val good = typed.zip(passage).takeWhile { (a, b) -> a == b }.size
    val mistake = good < typed.length
    val done = typed == passage
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Top) {
        Spacer(Modifier.height(32.dp))
        ScreenHeader("Last step", "Type this by hand.", subtitle = "Exactly as written, capitals and marks included. Pasting is switched off.")
        Spacer(Modifier.height(18.dp))
        Panel(Modifier.fillMaxWidth()) {
            Text(buildAnnotatedString {
                withStyle(SpanStyle(color = Palette.Gold)) { append(passage.take(good)) }
                withStyle(SpanStyle(color = Palette.Bone)) { append(passage.drop(good)) }
            }, style = MaterialTheme.typography.bodyLarge)
        }
        Spacer(Modifier.height(14.dp))
        NoPasteZone {
            OutlinedTextField(
                value = typed,
                onValueChange = { new ->
                    if (typedByHand(typed, new)) { typed = new.take(passage.length + 5); refused = false } else refused = true
                },
                isError = mistake || refused,
                supportingText = {
                    Text(when {
                        refused -> "Type one letter at a time. Pasting doesn't work here."
                        mistake -> "There's a mistake. Delete back to it to go on."
                        else -> "$good of ${passage.length} characters"
                    })
                },
                // Password type with autocorrect off: no suggestions, no whole-word inserts. Shown as plain text.
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Gold, unfocusedBorderColor = Palette.Line, cursorColor = Palette.Gold),
                modifier = Modifier.fillMaxWidth().height(220.dp)
            )
        }
        Spacer(Modifier.height(18.dp))
        DangerButton("Set a new password", Modifier.fillMaxWidth(), enabled = done, onClick = onDone)
        Spacer(Modifier.height(12.dp))
        GhostButton("Finish later", Modifier.fillMaxWidth(), color = Palette.Steel, onClick = onLater)
        Spacer(Modifier.height(24.dp))
    }
}
