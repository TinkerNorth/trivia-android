// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.view.KeyEvent
import android.view.View
import androidx.core.widget.NestedScrollView
import kotlin.math.sign

/**
 * How far a key scrolls a text [viewportPx] tall, or null for a key that does not scroll it: up and down
 * on the D-pad a third of the screen, so the eye keeps its place, and the page and channel keys (and
 * rewind and fast forward, which many remotes have instead) most of a screen.
 */
fun scrollDeltaFor(
    keyCode: Int,
    viewportPx: Int,
): Int? {
    val step = viewportPx / D_PAD_STEPS_PER_SCREEN
    val page = (viewportPx * PAGE_FRACTION).toInt()
    return when (keyCode) {
        KeyEvent.KEYCODE_DPAD_DOWN -> step
        KeyEvent.KEYCODE_DPAD_UP -> -step
        KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> page
        KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_MEDIA_REWIND -> -page
        else -> null
    }
}

/**
 * Lets the remote read [scroll], a column of text that can run taller than its place on the screen. This
 * view (the card around the column) takes the focus only while the text overflows, and the keys then
 * scroll it as scrollDeltaFor says; at either end a key moves the focus on, as from any other row. When
 * the text fits, only a screen that needs the card as its last control keeps it focusable.
 * Call the returned function when the other controls change without a layout change.
 */
fun View.scrollsTextWithDpad(
    scroll: NestedScrollView,
    isLastControl: () -> Boolean = { false },
): () -> Unit {
    val panel = this
    // A scroll view makes itself focusable, and would take the focus without showing it; the card is the
    // one stop, and once it becomes one on a screen where nothing has the focus, Android hands it the focus.
    scroll.isFocusable = false
    val refresh = { panel.isFocusable = scroll.overflows() || isLastControl() }
    val followOverflow = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> refresh() }
    scroll.addOnLayoutChangeListener(followOverflow)
    scroll.getChildAt(0)?.addOnLayoutChangeListener(followOverflow)
    setOnKeyListener { _, keyCode, event -> scroll.scrollByKey(keyCode, event) }
    refresh()
    return refresh
}

private fun NestedScrollView.overflows(): Boolean = canScrollVertically(DOWN) || canScrollVertically(UP)

// Both edges of a key are taken while the text can still move its way, so the key's release never moves
// the focus off the text; once it cannot, the key goes on to the focus search.
private fun NestedScrollView.scrollByKey(
    keyCode: Int,
    event: KeyEvent,
): Boolean {
    val delta = scrollDeltaFor(keyCode, height) ?: return false
    if (!canScrollVertically(delta.sign)) return false
    if (event.action == KeyEvent.ACTION_DOWN) smoothScrollBy(0, delta)
    return true
}

private const val D_PAD_STEPS_PER_SCREEN = 3
private const val PAGE_FRACTION = 0.9f
private const val DOWN = 1
private const val UP = -1
