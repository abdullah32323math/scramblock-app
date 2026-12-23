package com.scramblock.app.unlock

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import com.scramblock.app.data.Store
import com.scramblock.app.data.TrustedClock
import com.scramblock.app.data.Vault
import com.scramblock.app.guard.Engine
import com.scramblock.app.ui.components.Backdrop
import com.scramblock.app.ui.components.DangerButton
import com.scramblock.app.ui.components.DangerSign
import com.scramblock.app.ui.components.GhostButton
import com.scramblock.app.ui.components.PrimaryButton
import com.scramblock.app.ui.components.SectionLabel
import com.scramblock.app.ui.components.hexPath
import com.scramblock.app.ui.theme.Palette
import kotlinx.coroutines.delay

enum class UnlockPurpose {
    /** Break a running session with the full puzzle. */
    END_SESSION,
    /** One of the 2 weekly emergency unlocks: no puzzle. */
    EMERGENCY,
    /** Remove an install block: the puzzle twice. */
    REMOVE_INSTALL_BLOCK,
    /** The 1 monthly emergency removal of an install block: no puzzle. */
    EMERGENCY_INSTALL,
    /** Remove a forbidden website: the puzzle twice. */
    REMOVE_SITE_BLOCK,
    /** The 1 monthly emergency removal of a forbidden website: no puzzle. */
    EMERGENCY_SITE,
    /** Remove a forbidden Settings page: the puzzle twice. */
    REMOVE_SETTINGS_BLOCK,
    /** The 1 monthly emergency removal of a forbidden Settings page: no puzzle. */
    EMERGENCY_SETTINGS,
}

private sealed interface Step {
    data object Warning : Step
    data object Breathing : Step
    data object Confirm : Step
    data class Target(val round: Int) : Step
    data class Boxes(val round: Int) : Step
    data object Password : Step
    /** Type [REMOVE_APP_WORDS] nonsense words exactly (removing a forbidden app). */
    data object Typing : Step
}

private fun stepsFor(p: UnlockPurpose, hasReveal: Boolean): List<Step> {
    // Without the stored copy of the password (very old installs), fall back to typing it.
    fun puzzle(round: Int) = if (hasReveal) listOf(Step.Target(round), Step.Boxes(round)) else listOf(Step.Password)
    return when (p) {
        UnlockPurpose.END_SESSION -> listOf(Step.Warning, Step.Breathing, Step.Confirm) + puzzle(1)
        UnlockPurpose.EMERGENCY -> listOf(Step.Warning, Step.Breathing, Step.Confirm, Step.Password)
        UnlockPurpose.REMOVE_INSTALL_BLOCK ->
            listOf(Step.Warning, Step.Breathing, Step.Confirm) + puzzle(1) + (if (hasReveal) puzzle(2) else emptyList()) + Step.Typing
        UnlockPurpose.REMOVE_SITE_BLOCK, UnlockPurpose.REMOVE_SETTINGS_BLOCK ->
            listOf(Step.Warning, Step.Breathing, Step.Confirm) + puzzle(1) + (if (hasReveal) puzzle(2) else emptyList())
        UnlockPurpose.EMERGENCY_INSTALL, UnlockPurpose.EMERGENCY_SITE, UnlockPurpose.EMERGENCY_SETTINGS ->
            listOf(Step.Warning, Step.Confirm, Step.Password)
    }
}

/**
 * The commitment-breaking ritual. [onFinished] is called with true only when every step was passed;
 * the caller then performs the actual unlock (or it is done here for sessions).
 */
@Composable
fun UnlockFlow(purpose: UnlockPurpose, subject: String?, onFinished: (Boolean) -> Unit) {
    val context = LocalContext.current
    val password = remember { Vault.reveal() }
    val steps = remember { stepsFor(purpose, password != null) }
    // Kept through rotation. Leaving the ritual (back, Stay strong) throws it away, so the next try starts fresh.
    var index by rememberSaveable { mutableIntStateOf(0) }
    BackHandler { onFinished(false) }

    fun next() {
        if (index + 1 < steps.size) index++ else {
            when (purpose) {
                UnlockPurpose.END_SESSION -> Engine.breakSession(context, emergency = false)
                UnlockPurpose.EMERGENCY -> Engine.breakSession(context, emergency = true)
                else -> {}
            }
            onFinished(true)
        }
    }

    Backdrop(glow = Palette.Danger) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 24.dp)
        ) {
            // Step indicator
            Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                steps.forEachIndexed { i, _ ->
                    Box(
                        Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp))
                            .background(if (i <= index) Palette.Danger else Palette.Slate)
                    )
                }
            }
            AnimatedContent(targetState = index, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) },
                modifier = Modifier.weight(1f), label = "step") { i ->
                when (val step = steps[i]) {
                    Step.Warning -> WarningStep(purpose, subject, onContinue = ::next, onCancel = { onFinished(false) })
                    Step.Breathing -> BreathingStep(onDone = ::next, onCancel = { onFinished(false) })
                    Step.Confirm -> ConfirmStep(purpose, onContinue = ::next, onCancel = { onFinished(false) })
                    is Step.Target -> TargetStep(password!!, step.round, steps.count { it is Step.Target }, onSolved = ::next, onCancel = { onFinished(false) })
                    is Step.Boxes -> BoxesStep(step.round, steps.count { it is Step.Boxes }, onSolved = ::next, onCancel = { onFinished(false) })
                    Step.Password -> PasswordStep(onSolved = ::next, onCancel = { onFinished(false) })
                    Step.Typing -> TypingStep("Last step", REMOVE_APP_WORDS, "Remove the block", onLater = null,
                        onCancel = { onFinished(false) }, cancelLabel = "Stay strong") { next() }
                }
            }
        }
    }
}

@Composable
private fun WarningStep(purpose: UnlockPurpose, subject: String?, onContinue: () -> Unit, onCancel: () -> Unit) {
    val session = Store.activeSession()
    val remaining = session?.let { it.endAt - TrustedClock.now() } ?: 0L
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(0.6f))
        DangerSign(112.dp)
        Spacer(Modifier.height(28.dp))
        SectionLabel("Warning", color = Palette.Danger)
        Spacer(Modifier.height(10.dp))
        val title = when (purpose) {
            UnlockPurpose.END_SESSION, UnlockPurpose.EMERGENCY -> "You are about to break your commitment."
            UnlockPurpose.REMOVE_SITE_BLOCK, UnlockPurpose.EMERGENCY_SITE -> "You are about to unlock a forbidden website."
            UnlockPurpose.REMOVE_SETTINGS_BLOCK, UnlockPurpose.EMERGENCY_SETTINGS -> "You are about to unlock a forbidden Settings page."
            else -> "You are about to unlock a forbidden app."
        }
        Text(title, style = MaterialTheme.typography.headlineLarge, color = Palette.Bone, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        val body = when (purpose) {
            UnlockPurpose.END_SESSION -> "Past you made a promise for this moment. ${com.scramblock.app.guard.Notifications.formatRemaining(remaining)} stand between you and keeping it. Breaking it resets your streak."
            UnlockPurpose.EMERGENCY -> "Emergencies are for real emergencies. You have ${Store.emergenciesLeft()} left this week. Your streak stays, but the session ends now."
            UnlockPurpose.REMOVE_INSTALL_BLOCK -> "You forbade ${subject ?: "this app"} for a reason. To remove the block you will solve the scramble twice, then type $REMOVE_APP_WORDS nonsense words exactly."
            UnlockPurpose.EMERGENCY_INSTALL -> "This uses your one emergency removal for the next 30 days. After it, ${subject ?: "the app"} can be opened again."
            UnlockPurpose.REMOVE_SITE_BLOCK -> "You forbade ${subject ?: "this website"} for a reason. To remove it you will solve the scramble twice."
            UnlockPurpose.EMERGENCY_SITE -> "This uses your one emergency website removal for the next 30 days. After it, ${subject ?: "the website"} can be opened again."
            UnlockPurpose.REMOVE_SETTINGS_BLOCK -> "You forbade ${subject ?: "this page"} for a reason. To remove it you will solve the scramble twice."
            UnlockPurpose.EMERGENCY_SETTINGS -> "This uses your one emergency Settings removal for the next 30 days. After it, ${subject ?: "the page"} can be opened again."
        }
        Text(body, style = MaterialTheme.typography.bodyLarge, color = Palette.Steel, textAlign = TextAlign.Center)
        Spacer(Modifier.weight(1f))
        PrimaryButton("Stay strong", Modifier.fillMaxWidth(), onClick = onCancel)
        Spacer(Modifier.height(12.dp))
        GhostButton("I still want to break it", Modifier.fillMaxWidth(), color = Palette.Danger, onClick = onContinue)
        Spacer(Modifier.height(20.dp))
    }
}

private const val BREATH_SECONDS = 45

/** Guided breathing, 45 seconds unless [seconds] says otherwise. Leaving the screen starts it over. */
@Composable
internal fun BreathingStep(onDone: () -> Unit, onCancel: () -> Unit, seconds: Int = BREATH_SECONDS) {
    val BREATH_SECONDS = seconds
    var elapsedMs by remember { mutableLongStateOf(0L) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Counts only while the screen is visible. Leaving starts it over, and nothing runs in the background.
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (elapsedMs >= BREATH_SECONDS * 1000L) return@repeatOnLifecycle
            elapsedMs = 0
            val start = android.os.SystemClock.elapsedRealtime()
            while (elapsedMs < BREATH_SECONDS * 1000L) {
                delay(50)
                elapsedMs = android.os.SystemClock.elapsedRealtime() - start
            }
        }
    }
    val done = elapsedMs >= BREATH_SECONDS * 1000L
    // Cycle: inhale 4 s, hold 2 s, exhale 6 s, hold 1 s.
    val cycle = 13_000L
    val t = elapsedMs % cycle
    val (phase, scaleTarget) = when {
        t < 4000 -> "Breathe in" to 1f
        t < 6000 -> "Hold" to 1f
        t < 12000 -> "Breathe out" to 0.45f
        else -> "Hold" to 0.45f
    }
    val scale by animateFloatAsState(
        scaleTarget, animationSpec = tween(if (scaleTarget == 1f) 4000 else 6000, easing = FastOutSlowInEasing), label = "breath"
    )
    val progress by animateFloatAsState((elapsedMs / (BREATH_SECONDS * 1000f)).coerceIn(0f, 1f), tween(100, easing = LinearEasing), label = "p")

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(24.dp))
        SectionLabel("Pause", color = Palette.Calm)
        Spacer(Modifier.height(8.dp))
        Text("Breathe before you decide.", style = MaterialTheme.typography.headlineMedium, color = Palette.Bone, textAlign = TextAlign.Center)
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2, size.height / 2)
                val rMax = size.minDimension / 2
                drawArc(Palette.Slate, 0f, 360f, false, style = Stroke(6.dp.toPx()))
                drawArc(Palette.Calm, -90f, 360f * progress, false, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
                for (k in 3 downTo 1) {
                    drawPath(hexPath(c, rMax * 0.8f * scale * (k / 3f), -90f + k * 10f),
                        Palette.Calm.copy(alpha = 0.10f + 0.08f * (3 - k)))
                }
                drawPath(hexPath(c, rMax * 0.8f * scale, -90f), Palette.Calm, style = Stroke(2.dp.toPx()))
            }
            Text(if (done) "Done" else phase, style = MaterialTheme.typography.titleLarge, color = Palette.Bone)
        }
        Spacer(Modifier.height(20.dp))
        val left = ((BREATH_SECONDS * 1000L - elapsedMs + 999) / 1000).coerceAtLeast(0)
        Text(if (done) "Now decide with a clear head." else "$left s", style = MaterialTheme.typography.titleMedium, color = Palette.Steel)
        Spacer(Modifier.weight(1f))
        PrimaryButton("Stay strong", Modifier.fillMaxWidth(), onClick = onCancel)
        Spacer(Modifier.height(12.dp))
        GhostButton("Continue", Modifier.fillMaxWidth(), enabled = done, color = Palette.Danger, onClick = onDone)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun ConfirmStep(purpose: UnlockPurpose, onContinue: () -> Unit, onCancel: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Text("Still sure?", style = MaterialTheme.typography.displayMedium, color = Palette.Bone, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Text(
            when (purpose) {
                UnlockPurpose.END_SESSION -> "The urge you feel now will pass in minutes. The regret of quitting lasts longer."
                UnlockPurpose.EMERGENCY -> "Only continue if this is a genuine emergency."
                else -> "Discipline is choosing what you want most over what you want now."
            },
            style = MaterialTheme.typography.bodyLarge, color = Palette.Steel, textAlign = TextAlign.Center
        )
        Spacer(Modifier.weight(1f))
        PrimaryButton("Keep my word", Modifier.fillMaxWidth(), onClick = onCancel)
        Spacer(Modifier.height(12.dp))
        DangerButton("Yes, continue", Modifier.fillMaxWidth(), onClick = onContinue)
        Spacer(Modifier.height(20.dp))
    }
}

/** Emergency path: just your normal password. */
@Composable
private fun PasswordStep(onSolved: () -> Unit, onCancel: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var attempts by remember { mutableIntStateOf(0) }
    var cooldown by remember { mutableIntStateOf(0) }
    LaunchedEffect(cooldown) { if (cooldown > 0) { delay(1000); cooldown-- } }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        SectionLabel("Password")
        Spacer(Modifier.height(8.dp))
        Text("Enter your password.", style = MaterialTheme.typography.headlineMedium, color = Palette.Bone)
        Spacer(Modifier.height(6.dp))
        Text("Forgot it? You tab > Forgot password.", style = MaterialTheme.typography.bodyMedium, color = Palette.SteelDim)
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = typed, onValueChange = { typed = it.take(14); error = null }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            isError = error != null,
            supportingText = { Text(error ?: " ") },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Gold, unfocusedBorderColor = Palette.Line, cursorColor = Palette.Gold),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.weight(1f))
        PrimaryButton("Stay strong", Modifier.fillMaxWidth(), onClick = onCancel)
        Spacer(Modifier.height(12.dp))
        DangerButton(if (cooldown > 0) "Wait ${cooldown}s" else "Unlock", Modifier.fillMaxWidth(), enabled = typed.isNotEmpty() && cooldown == 0) {
            if (Vault.verify(typed)) onSolved() else {
                attempts++; typed = ""
                error = "Wrong password."
                cooldown = (5 shl (attempts - 1).coerceAtMost(4)).coerceAtMost(60)
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

