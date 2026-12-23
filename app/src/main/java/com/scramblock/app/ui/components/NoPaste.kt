package com.scramblock.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus

/**
 * Keeps text that must be typed by hand from being pasted in.
 * - No copy/paste menu on long press ([NoTextToolbar]).
 * - [typedByHand] only accepts one new character at the end, or deleting from the end, so a paste,
 *   a clipboard suggestion, autofill, dragged text or a keyboard filling in a whole word is refused.
 * Use with KeyboardType.Password and autocorrect off, which also turns keyboard suggestions off.
 */
object NoTextToolbar : TextToolbar {
    override val status: TextToolbarStatus get() = TextToolbarStatus.Hidden
    override fun hide() {}
    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) {}
}

/** True when [new] is [old] plus one typed character at the end, or [old] with characters removed from the end. */
fun typedByHand(old: String, new: String): Boolean =
    (new.length == old.length + 1 && new.startsWith(old)) ||
        (new.length < old.length && old.startsWith(new)) ||
        new == old

/** Hides the copy/paste menu for every text field inside [content]. */
@Composable
fun NoPasteZone(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTextToolbar provides NoTextToolbar, content = content)
}
