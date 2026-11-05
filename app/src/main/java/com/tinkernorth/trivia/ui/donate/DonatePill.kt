// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.donate

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.core.view.isVisible
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.databinding.ViewDonatePillBinding
import com.tinkernorth.trivia.ui.common.animationsDisabled
import com.tinkernorth.trivia.ui.common.slidePillIn
import com.tinkernorth.trivia.ui.common.slidePillOut

private const val HEARTBEAT_SCALE = 1.12f

/**
 * The support reminder row (view_donate_pill.xml) on a screen: Support calls [onSupport] and Not now
 * [onNotNow]. Whether it shows is the screen's state (donatePillShown); this draws it. It slides in when it
 * appears and out when it goes, and its heart beats while it shows, all of it in one step with animations
 * removed. The screen moves the focus off the row before it goes.
 */
class DonatePill(
    private val binding: ViewDonatePillBinding,
    onSupport: () -> Unit,
    onNotNow: () -> Unit,
) {
    private var shown = false
    private val heartbeat: ObjectAnimator? =
        binding.donatePillHeart.takeUnless { it.context.animationsDisabled() }?.let(::heartbeatOf)

    init {
        binding.btnDonatePillSupport.setOnClickListener { onSupport() }
        binding.btnDonatePillDismiss.setOnClickListener { onNotNow() }
        // An endless animator on a view that left the window keeps a frame callback alive for nothing.
        binding.donatePillHeart.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view: View) {
                    if (shown) heartbeat?.start()
                }

                override fun onViewDetachedFromWindow(view: View) {
                    heartbeat?.cancel()
                }
            },
        )
    }

    fun render(show: Boolean) {
        if (show == shown) return
        shown = show
        val pill = binding.root
        if (show) {
            pill.isVisible = true
            slidePillIn(pill)
            heartbeat?.start()
        } else {
            slidePillOut(pill) {
                if (!shown) {
                    pill.isVisible = false
                    heartbeat?.cancel()
                }
            }
        }
    }
}

private fun heartbeatOf(heart: View): ObjectAnimator =
    ObjectAnimator
        .ofPropertyValuesHolder(
            heart,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, HEARTBEAT_SCALE),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, HEARTBEAT_SCALE),
        ).apply {
            duration = heart.resources.getInteger(R.integer.motion_duration_pulse).toLong()
            repeatCount = ObjectAnimator.INFINITE
            repeatMode = ObjectAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
