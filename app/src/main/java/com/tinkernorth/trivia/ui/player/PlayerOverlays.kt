// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.view.View
import androidx.core.view.isVisible
import com.tinkernorth.trivia.databinding.ActivityPlayerBinding
import com.tinkernorth.trivia.ui.common.StringLookup
import com.tinkernorth.trivia.ui.common.resolve

/**
 * Shows the overlay a PlayerUiState asks for (getting ready, a failure, the ready card), at most one,
 * filled in with its words. When an overlay
 * comes up, its first button takes the focus (focusedByDefault does it from API 26; the request covers
 * 24 and 25 and an overlay that comes back); an overlay already up keeps whatever has the focus.
 */
class PlayerOverlays(
    private val binding: ActivityPlayerBinding,
    private val strings: StringLookup,
) {
    private var shown: Class<out PlayerOverlay>? = null

    fun render(overlay: PlayerOverlay) {
        binding.overlayPrepare.root.isVisible = overlay is PlayerOverlay.Preparing
        binding.overlayFailure.root.isVisible = overlay is PlayerOverlay.Failed
        binding.overlayReady.root.isVisible = overlay is PlayerOverlay.Ready
        when (overlay) {
            PlayerOverlay.None, is PlayerOverlay.Paused, is PlayerOverlay.Finished -> Unit
            is PlayerOverlay.Preparing -> renderPreparing(overlay)
            is PlayerOverlay.Failed -> renderFailed(overlay)
            is PlayerOverlay.Ready -> renderReady(overlay)
        }
        if (overlay.javaClass != shown) {
            shown = overlay.javaClass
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
        binding.overlayFailure.failureMessage.text = overlay.message.resolve(strings)
        binding.overlayFailure.btnRetry.isVisible = overlay.canRetry
    }

    private fun renderReady(overlay: PlayerOverlay.Ready) {
        binding.overlayReady.readySummary.text = overlay.summary.resolve(strings)
        binding.overlayReady.readyLine.text = overlay.line.resolve(strings)
    }

    private fun initialFocusOf(overlay: PlayerOverlay): View? =
        when (overlay) {
            PlayerOverlay.None, is PlayerOverlay.Paused, is PlayerOverlay.Finished -> null
            is PlayerOverlay.Preparing -> binding.overlayPrepare.btnCancelPreparation
            is PlayerOverlay.Failed -> if (overlay.canRetry) binding.overlayFailure.btnRetry else binding.overlayFailure.btnCancelFailure
            is PlayerOverlay.Ready -> binding.overlayReady.btnStart
        }
}
