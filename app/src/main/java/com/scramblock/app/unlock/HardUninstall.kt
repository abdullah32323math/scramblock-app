package com.scramblock.app.unlock

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.scramblock.app.admin.Owner
import com.scramblock.app.data.Store
import com.scramblock.app.data.TrustedClock
import com.scramblock.app.guard.Engine
import com.scramblock.app.guard.Policy
import com.scramblock.app.ui.components.Backdrop
import com.scramblock.app.ui.components.DangerButton
import com.scramblock.app.ui.components.DangerSign
import com.scramblock.app.ui.components.GhostButton
import com.scramblock.app.ui.components.NoPasteZone
import com.scramblock.app.ui.components.Panel
import com.scramblock.app.ui.components.PrimaryButton
import com.scramblock.app.ui.components.ScreenHeader
import com.scramblock.app.ui.components.SectionLabel
import com.scramblock.app.ui.components.formatClock
import com.scramblock.app.ui.components.rememberTrustedNow
import com.scramblock.app.ui.theme.Palette
import kotlin.random.Random

/** Wait before anything else (0 for none). Survives closing the app, restarts and clock changes. */
const val HARD_UNINSTALL_WAIT_MS = 10L * 60 * 1000
/** Guided breathing after the wait. */
const val HARD_UNINSTALL_BREATH_SECONDS = 60
/** Words in the first paragraph to type. */
const val HARD_UNINSTALL_WORDS_FIRST = 15
/** Words in the second paragraph to type. */
const val HARD_UNINSTALL_WORDS_SECOND = 30
/** About one letter in this many is a capital. */
const val HARD_UNINSTALL_CAPITAL_EVERY = 4
/** Words to type, after the puzzles, to remove a forbidden app. */
const val REMOVE_APP_WORDS = 6
/** Marks used in the texts: all on the first symbols page of common phone keyboards. */
private const val END_MARKS = "!?"


private val words = listOf(
    "brumo", "tavek", "sorna", "quaped", "vintor", "mepsa", "drogan", "fuzet", "harnep", "jovar", "kesto", "narbe",
    "pomrax", "ruvet", "sagdo", "tenvor", "umbar", "vosket", "wardo", "zempa", "crovan", "dusket", "frabo", "gornet",
    "huvar", "kampet", "mordas", "nuvep", "presko", "quorb", "rastem", "sumba", "torvex", "vebrot", "xandor", "yurmo",
)

/**
 * A fresh nonsense text: words of mixed small and capital letters (about one capital in
 * [HARD_UNINSTALL_CAPITAL_EVERY] letters), single spaces, apostrophes inside some words and "!" or "?" after some.
 * Every text has at least one apostrophe, one "!" and one "?"; about one word in three carries a mark.
 * i and l are never capitalised, so no capital I sits next to a small l that looks the same. No digits, so no O and 0.
 */
fun newHardUninstallText(count: Int, random: Random = Random.Default): String {
    val ws = MutableList(count) {
        words[random.nextInt(words.size)].map { c ->
            if (c != 'i' && c != 'l' && random.nextInt(HARD_UNINSTALL_CAPITAL_EVERY) == 0) c.uppercaseChar() else c
        }.joinToString("")
    }
    val marks = maxOf(3, count / 3)
    val kinds = (listOf('\'', '!', '?') + List(marks - 3) { "'!?"[random.nextInt(3)] }).shuffled(random)
    val apostrophe = (0 until count).shuffled(random).toMutableList()
    val ending = (0 until count).shuffled(random).toMutableList()
    for (k in kinds) {
        if (k == '\'') {
            val i = apostrophe.removeFirstOrNull() ?: continue
            val w = ws[i]; val at = 1 + random.nextInt(w.length - 1)
            ws[i] = w.substring(0, at) + "'" + w.substring(at)
        } else {
            val i = ending.removeFirstOrNull() ?: continue
            ws[i] = ws[i] + k
        }
    }
    return ws.joinToString(" ")
}

/** Apostrophes that keyboards may put in by themselves count as the plain one. */
private fun plainApostrophes(s: String) = s.map { if (it == '\u2019' || it == '\u2018' || it == '\u02BC' || it == '\u2032') '\'' else it }.joinToString("")

/**
 * Checks a new value of the typing box against [passage]. Returns the text to keep and, after a slip,
 * the reason to show. Several correct characters at once are fine (some keyboards send whole words);
 * anything that doesn't match the passage restarts from the beginning.
 */
fun checkHardTyping(passage: String, typed: String): Pair<String, String?> {
    val new = plainApostrophes(typed)
    val k = new.zip(passage).takeWhile { (a, b) -> a == b }.size
    if (k == new.length && new.length <= passage.length) return new to null
    val got = new.getOrNull(k)
    val want = passage.getOrNull(k)
    val why = when {
        want == null -> "There's nothing more to type after the last word, so start again from the beginning."
        got == '.' && (want == ' ' || new.getOrNull(k + 1) == ' ') ->
            "A full stop appeared there. Some keyboards add one after two spaces, so type one space only. Start again from the beginning."
        got != null && got.isLetter() && got.lowercaseChar() == want.lowercaseChar() ->
            "Capitals count: that letter should be \"$want\". Start again from the beginning."
        want == ' ' -> "A space was needed there. Start again from the beginning."
        got == ' ' -> "You typed a space where \"$want\" was needed. Start again from the beginning."
        !want.isLetter() -> "That should be \"$want\". Start again from the beginning."
        else -> "You typed a wrong character, so start again from the beginning."
    }
    return "" to why
}

private enum class HardStep { Explain, Waiting, Breathing, First, Second }

/**
 * The slow way out: works even during a session or with forbidden items, and needs no password.
 * Steps: a [HARD_UNINSTALL_WAIT_MS] wait, [HARD_UNINSTALL_BREATH_SECONDS] s of breathing, then two paragraphs of
 * nonsense words ([HARD_UNINSTALL_WORDS_FIRST], then [HARD_UNINSTALL_WORDS_SECOND]) typed exactly. A slip restarts only
 * the paragraph being typed. Each finished step is saved, so closing the app or restarting the phone picks up at the
 * next unfinished step; a step left half done starts over, and "Cancel the uninstall" clears everything.
 * At the end the session is ended (counted as broken), the forbidden lists are cleared, device admin is switched
 * off and Android's uninstall prompt opens.
 */
@Composable
fun HardUninstallFlow(onClose: () -> Unit) {
    val state by Store.state.collectAsState()
    val now by rememberTrustedNow()
    val start = state.hardUninstallStart
    val done = state.hardUninstallDone
    var waitSeen by remember { mutableStateOf(false) }
    val waitOver = start != null && now >= start + HARD_UNINSTALL_WAIT_MS
    val step = when {
        start == null -> HardStep.Explain
        done >= 2 -> HardStep.Second
        done == 1 -> HardStep.First
        waitOver && (waitSeen || HARD_UNINSTALL_WAIT_MS == 0L) -> HardStep.Breathing
        else -> HardStep.Waiting
    }
    val cancel = { Store.update { it.copy(hardUninstallStart = null, hardUninstallDone = 0) }; onClose() }
    BackHandler { onClose() }
    Backdrop(glow = Palette.Danger) {
        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 24.dp)) {
            when (step) {
                HardStep.Explain -> ExplainStep(
                    onStart = { Store.update { it.copy(hardUninstallStart = TrustedClock.now(), hardUninstallDone = 0) } },
                    onCancel = onClose,
                )
                HardStep.Waiting -> HardWaitingStep(
                    start = start ?: now, now = now,
                    onReady = { waitSeen = true },
                    onLater = onClose,
                    onCancelRequest = cancel,
                )
                HardStep.Breathing -> BreathingStep(
                    onDone = { Store.update { it.copy(hardUninstallDone = 1) } },
                    onCancel = onClose,
                    seconds = HARD_UNINSTALL_BREATH_SECONDS,
                )
                HardStep.First -> key(1) {
                    TypingStep("Hard uninstall · paragraph 1 of 2", HARD_UNINSTALL_WORDS_FIRST, "Continue", onLater = onClose, onCancel = cancel) {
                        Store.update { it.copy(hardUninstallDone = 2) }
                    }
                }
                HardStep.Second -> key(2) {
                    TypingStep("Hard uninstall · paragraph 2 of 2", HARD_UNINSTALL_WORDS_SECOND, "Uninstall Scramblock", onLater = onClose, onCancel = cancel) { ctx ->
                        finishHardUninstall(ctx)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExplainStep(onStart: () -> Unit, onCancel: () -> Unit) {
    val wait = if (HARD_UNINSTALL_WAIT_MS >= 60_000) "a ${HARD_UNINSTALL_WAIT_MS / 60_000}-minute wait" else "a ${HARD_UNINSTALL_WAIT_MS / 1000}-second wait"
    val breath = if (HARD_UNINSTALL_BREATH_SECONDS >= 60) "${HARD_UNINSTALL_BREATH_SECONDS / 60} minute" else "$HARD_UNINSTALL_BREATH_SECONDS seconds"
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(40.dp))
        DangerSign(72.dp)
        Spacer(Modifier.height(18.dp))
        ScreenHeader("Hard uninstall", "The slow way out.")
        Spacer(Modifier.height(14.dp))
        Panel(Modifier.fillMaxWidth()) {
            Text(
                "This works even during a session or with forbidden items, and needs no password. It costs you:\n\n" +
                    (if (HARD_UNINSTALL_WAIT_MS > 0) "• $wait first. You can close Scramblock meanwhile.\n" else "") +
                    "• $breath of breathing.\n" +
                    "• typing two paragraphs of nonsense words exactly, $HARD_UNINSTALL_WORDS_FIRST words and then $HARD_UNINSTALL_WORDS_SECOND, " +
                    "with capitals, apostrophes, ! and ? mixed in. One wrong character or space starts that paragraph over.\n\n" +
                    "Each finished step is kept if you leave and come back. At the end your session is ended and counted as broken, " +
                    "your forbidden apps, websites and Settings pages are cleared, uninstall protection is switched off, " +
                    "and Android asks you to confirm the uninstall.",
                style = MaterialTheme.typography.bodyLarge, color = Palette.Steel
            )
        }
        Spacer(Modifier.weight(1f, fill = false))
        Spacer(Modifier.height(24.dp))
        PrimaryButton("Keep Scramblock", Modifier.fillMaxWidth(), onClick = onCancel)
        Spacer(Modifier.height(12.dp))
        GhostButton("Start", Modifier.fillMaxWidth(), color = Palette.Danger, onClick = onStart)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun HardWaitingStep(start: Long, now: Long, onReady: () -> Unit, onLater: () -> Unit, onCancelRequest: () -> Unit) {
    val left = (start + HARD_UNINSTALL_WAIT_MS - now).coerceAtLeast(0)
    val ready = left == 0L
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        SectionLabel(if (ready) "Ready" else "Waiting", color = Palette.Calm)
        Spacer(Modifier.height(12.dp))
        Text(if (ready) "00:00" else formatClock(left), style = MaterialTheme.typography.displayLarge, color = Palette.Gold)
        Spacer(Modifier.height(12.dp))
        Text(
            if (ready) "The wait is over. Next comes a short breathing exercise."
            else "You can close Scramblock. The wait keeps going, even if you restart the phone or change the clock.",
            style = MaterialTheme.typography.bodyLarge, color = Palette.Steel, textAlign = TextAlign.Center
        )
        Spacer(Modifier.weight(1f))
        if (ready) PrimaryButton("Continue", Modifier.fillMaxWidth(), onClick = onReady)
        else PrimaryButton("Close for now", Modifier.fillMaxWidth(), onClick = onLater)
        Spacer(Modifier.height(12.dp))
        GhostButton("Cancel the uninstall", Modifier.fillMaxWidth(), color = Palette.Steel, onClick = onCancelRequest)
        Spacer(Modifier.height(20.dp))
    }
}

/**
 * Type a fresh nonsense text exactly. A slip clears the typing and shows why; leaving the screen starts over
 * with a new text. [onLater] (when given) shows "Finish later"; [cancelLabel] names the way out.
 */
@Composable
internal fun TypingStep(
    eyebrow: String, words: Int, doneLabel: String,
    onLater: (() -> Unit)?, onCancel: () -> Unit, cancelLabel: String = "Cancel the uninstall", onDone: (Context) -> Unit,
) {
    val context = LocalContext.current
    // A new text each time this step opens; leaving the screen starts this paragraph over with a new one.
    var passage by remember { mutableStateOf(newHardUninstallText(words)) }
    var typed by remember { mutableStateOf("") }
    var why by remember { mutableStateOf<String?>(null) }
    var tries by remember { mutableIntStateOf(1) }
    val lifecycle = LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP) { passage = newHardUninstallText(words); typed = ""; why = null; tries = 1 }
        }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { lifecycle.lifecycle.removeObserver(obs) }
    }
    val done = typed == passage
    val next = passage.drop(typed.length).trimStart().split(' ').take(3).joinToString(" ")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Top) {
        Spacer(Modifier.height(28.dp))
        ScreenHeader(eyebrow, "Type this exactly.",
            subtitle = "Capitals, apostrophes, ! and ? count. One wrong character or space starts this text over. Pasting is switched off.")
        Spacer(Modifier.height(16.dp))
        Panel(Modifier.fillMaxWidth()) {
            Text(buildAnnotatedString {
                withStyle(SpanStyle(color = Palette.Gold)) { append(passage.take(typed.length)) }
                withStyle(SpanStyle(color = Palette.Bone)) { append(passage.drop(typed.length)) }
            }, style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace)
        }
        Spacer(Modifier.height(12.dp))
        if (!done) {
            SectionLabel("Next", color = Palette.Steel)
            Text(next, style = MaterialTheme.typography.headlineMedium, fontFamily = FontFamily.Monospace, color = Palette.Bone)
            Spacer(Modifier.height(12.dp))
        }
        NoPasteZone {
            OutlinedTextField(
                value = typed,
                onValueChange = { new ->
                    val (keep, reason) = checkHardTyping(passage, new)
                    typed = keep
                    if (reason != null) { why = reason; tries++ } else if (keep.isNotEmpty()) why = null
                },
                isError = why != null,
                supportingText = { Text(why ?: "${typed.length} of ${passage.length} characters · try $tries") },
                textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace, color = Palette.Bone),
                // Password keyboard with autocorrect and automatic capitals off: no suggestions or whole-word guesses.
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false,
                    capitalization = KeyboardCapitalization.None),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Gold, unfocusedBorderColor = Palette.Line, cursorColor = Palette.Gold),
                modifier = Modifier.fillMaxWidth().height(140.dp)
            )
        }
        Spacer(Modifier.height(18.dp))
        DangerButton(doneLabel, Modifier.fillMaxWidth(), enabled = done) { onDone(context) }
        Spacer(Modifier.height(12.dp))
        if (onLater != null) {
            GhostButton("Finish later", Modifier.fillMaxWidth(), color = Palette.Steel, onClick = onLater)
            Spacer(Modifier.height(12.dp))
        }
        GhostButton(cancelLabel, Modifier.fillMaxWidth(), color = Palette.Steel, onClick = onCancel)
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * Ends the session (counted as broken), clears the forbidden lists, switches device admin off and opens
 * Android's uninstall prompt. If the person backs out of the prompt, Scramblock stays installed with
 * nothing locked and device admin off, so nothing blocks until they lock something again.
 */
private fun finishHardUninstall(context: Context) {
    if (Store.activeSession() != null) Engine.breakSession(context, emergency = false)
    Store.update { it.copy(installBlocks = emptyList(), siteBlocks = emptyList(), settingsBlocks = emptyList(), hardUninstallStart = null, hardUninstallDone = 0) }
    Owner.removeAdmin(context)
    Policy.noteOwnUninstallPrompt()
    try {
        context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {}
}
