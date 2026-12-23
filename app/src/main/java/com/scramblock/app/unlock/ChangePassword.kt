package com.scramblock.app.unlock

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.scramblock.app.ui.components.Backdrop
import com.scramblock.app.ui.screens.PasswordSetup
import com.scramblock.app.ui.theme.Palette

/**
 * You tab > Change password. Two steps first, as a small cost: [BREATH_SECONDS] of guided breathing (leaving the
 * screen starts it again), then the ten moving boxes, where the current password goes into the one real box.
 * Only then the new password screen, which doesn't ask for the current one again. Closing it at any point
 * changes nothing. A new password never ends a session, and the button is locked during one.
 */
@Composable
fun ChangePasswordFlow(onClose: (changed: Boolean) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler { onClose(false) }
    Backdrop(glow = Palette.Danger) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { i ->
                    Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp))
                        .background(if (i <= step) Palette.Danger else Palette.Slate))
                }
            }
            Box(Modifier.weight(1f)) {
                when (step) {
                    0 -> BreathingStep(onDone = { step = 1 }, onCancel = { onClose(false) })
                    1 -> BoxesStep(1, 1, onSolved = { step = 2 }, onCancel = { onClose(false) })
                    else -> PasswordSetup(onDone = { onClose(true) }, title = "New key.", requireCurrent = false, eyebrow = "New password")
                }
            }
        }
    }
}
