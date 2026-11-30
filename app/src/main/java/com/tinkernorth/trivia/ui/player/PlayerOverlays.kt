// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.tinkernorth.trivia.databinding.ActivityPlayerBinding
import com.tinkernorth.trivia.ui.common.StringLookup
import com.tinkernorth.trivia.ui.common.resolve

/**
 * Shows the overlay a PlayerUiState asks for, at most one, filled in with its words. When an overlay
 * comes up, its first button takes the focus (focusedByDefault does it from API 26; the request covers
 * 24 and 25 and an overlay that comes back); an overlay already up keeps whatever has the focus, so
 * pressing Next on the pause overlay leaves the focus on Next. A hidden overlay's buttons take no focus.
 */
class PlayerOverlays(
    private val binding: ActivityPlayerBinding,
    private val strings: StringLookup,
) {
    private var shown: Class<out PlayerOverlay>? = null
    private val slideAccessibility = binding.slideCanvas.importantForAccessibility

    fun render(overlay: PlayerOverlay) {
        binding.overlayPrepare.root.showsWhen(overlay is PlayerOverlay.Preparing)
        binding.overlayFailure.root.showsWhen(overlay is PlayerOverlay.Failed)
        binding.overlayReady.root.showsWhen(overlay is PlayerOverlay.Ready)
        binding.overlayPause.root.showsWhen(overlay is PlayerOverlay.Paused)
        when (overlay) {
            PlayerOverlay.None -> Unit
            is PlayerOverlay.Preparing -> renderPreparing(overlay)
            is PlayerOverlay.Failed -> renderFailed(overlay)
            is PlayerOverlay.Ready -> renderReady(overlay)
            is PlayerOverlay.Paused -> renderPaused(overlay)
        }
        if (overlay.javaClass != shown) {
            shown = overlay.javaClass
            binding.slideCanvas.importantForAccessibility =
                if (overlay == PlayerOverlay.None) slideAccessibility else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            initialFocusOf(overlay)?.requestFocus()
        }
    }

    private fun renderPreparing(overlay: PlayerOverlay.Preparing) {
        val prepare = binding.overlayPrepare
        prepare.prepareStep.text = overlay.step.resolve(strings)
        val progress = prepare.prepareProgress
        if (overlay.total > 0) {
            progress.isIndeterminate = false
            progress.max = overlay.total
            progress.setProgressCompat(overlay.done, true)
        } else {
            progress.isIndeterminate = true
        }
        prepare.prepareCount.isVisible = overlay.count != null
        prepare.prepareCount.text = overlay.count?.resolve(strings)
    }

    private fun renderFailed(overlay: PlayerOverlay.Failed) {
        binding.overlayFailure.failureTitle.text = overlay.title.resolve(strings)
        binding.overlayFailure.failureMessage.text = overlay.message.resolve(strings)
        binding.overlayFailure.btnRetry.isVisible = overlay.canRetry
    }

    private fun renderReady(overlay: PlayerOverlay.Ready) {
        binding.overlayReady.readySummary.text = overlay.summary.resolve(strings)
        binding.overlayReady.readyLine.text = overlay.line.resolve(strings)
    }

    private fun renderPaused(overlay: PlayerOverlay.Paused) {
        val pause = binding.overlayPause
        pause.pausedTitle.text = overlay.packTitle
        pause.pausedStatus.text = overlay.status.resolve(strings)
        pause.aboutCredits.isVisible = overlay.credits != null
        pause.aboutCredits.text = overlay.credits
        pause.aboutMusic.isVisible = overlay.music != null
        pause.aboutMusic.text = overlay.music?.resolve(strings)
        pause.aboutLabel.isVisible = overlay.credits != null || overlay.music != null
    }

    private fun initialFocusOf(overlay: PlayerOverlay): View? =
        when (overlay) {
            PlayerOverlay.None -> null
            is PlayerOverlay.Preparing -> binding.overlayPrepare.btnCancelPreparation
            is PlayerOverlay.Failed -> if (overlay.canRetry) binding.overlayFailure.btnRetry else binding.overlayFailure.btnCancelFailure
            is PlayerOverlay.Ready -> binding.overlayReady.btnStart
            is PlayerOverlay.Paused -> binding.overlayPause.btnResume
        }
}

// A hidden overlay keeps its buttons out of the focus as well as out of sight. Android puts the focus back
// on the view that had it when the screen was saved, and for a screen made again after the app was closed
// in the background that can be a button of an overlay the show has since left (Cancel, of a preparation
// that ended with the app), which would then hold the focus unseen under the overlay on screen. The
// buttons are shut out before the overlay goes, so a focus it held moves on as the overlay hides.
private fun ViewGroup.showsWhen(shown: Boolean) {
    if (shown) {
        descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
        isVisible = true
    } else {
        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        isVisible = false
    }
}
