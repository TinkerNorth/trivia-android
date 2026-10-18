// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.portrait

import com.tinkernorth.trivia.core.model.DEFAULT_FOCUS
import com.tinkernorth.trivia.core.model.Focus
import com.tinkernorth.trivia.core.model.PortraitMode
import com.tinkernorth.trivia.core.model.PortraitSources

/** A downloaded picture as preparation measured it. */
data class PictureFacts(
    val widthPx: Int,
    val heightPx: Int,
    val hasAlpha: Boolean,
)

/**
 * What preparation found for each of a portrait's pictures: null where the pack named none, the
 * download failed or the picture would not decode. [segmentationFailed] says cutting the original out
 * on this device was tried and failed, or its mask fell short of the quality gate.
 */
data class PortraitAvailability(
    val silhouette: PictureFacts? = null,
    val cutout: PictureFacts? = null,
    val original: PictureFacts? = null,
    val segmentationFailed: Boolean = false,
)

/** How a mystery star portrait is drawn. Pictures are named by the pack's absolute URLs. */
sealed interface PortraitPlan {
    val mode: PortraitMode

    /** The pack's own pair: the silhouette's alpha is the mask and the cutout is the reveal. */
    data class Prepared(
        val silhouette: String,
        val cutout: String,
    ) : PortraitPlan {
        override val mode: PortraitMode get() = PortraitMode.Prepared
    }

    /** The cutout alone: its alpha is the mask and the picture itself is the reveal. */
    data class Derived(
        val cutout: String,
    ) : PortraitPlan {
        override val mode: PortraitMode get() = PortraitMode.Derived
    }

    /** The original photo, cut out on this device during preparation around [focus]. */
    data class OnDevice(
        val original: String,
        val focus: Focus,
    ) : PortraitPlan {
        override val mode: PortraitMode get() = PortraitMode.OnDevice
    }

    /** No cut-out: a "?" medallion on the question, and on the answer [fallbackOriginal] when it arrived, else the name only. */
    data class Placeholder(
        val fallbackOriginal: String?,
    ) : PortraitPlan {
        override val mode: PortraitMode get() = PortraitMode.Placeholder
    }
}

/**
 * The first way down the contract's order (docs/api.md, Portrait) that the pictures that arrived
 * allow: the silhouette with the cutout, the cutout alone, the original cut out on this device, then
 * the placeholder. A picture without alpha counts as missing, and a silhouette counts only beside a
 * cutout of exactly its size.
 */
fun portraitPlanFor(
    sources: PortraitSources,
    availability: PortraitAvailability,
): PortraitPlan {
    val cutout = sources.cutout?.takeIf { availability.cutout?.hasAlpha == true }
    val silhouette = sources.silhouette?.takeIf { isMaskFor(availability.silhouette, availability.cutout) }
    val original = sources.original?.takeIf { availability.original != null }
    return when {
        silhouette != null && cutout != null -> PortraitPlan.Prepared(silhouette, cutout)
        cutout != null -> PortraitPlan.Derived(cutout)
        original != null && !availability.segmentationFailed -> PortraitPlan.OnDevice(original, focusOrDefault(sources.focus))
        else -> PortraitPlan.Placeholder(fallbackOriginal = original)
    }
}

/**
 * What is left to draw a portrait with once [failed] could not be made from these pictures, so that
 * portraitPlanFor takes the next way down the order: a silhouette that makes no mask leaves the cutout
 * alone, a cutout that makes none takes the silhouette with it (a silhouette counts only beside its
 * cutout), and a cut-out on the device that fails leaves the placeholder with the original photo.
 */
fun PortraitAvailability.without(failed: PortraitPlan): PortraitAvailability =
    when (failed) {
        is PortraitPlan.Prepared -> copy(silhouette = null)
        is PortraitPlan.Derived -> copy(cutout = null)
        is PortraitPlan.OnDevice -> copy(segmentationFailed = true)
        is PortraitPlan.Placeholder -> this
    }

/** [focus] when both its coordinates are fractions from 0 to 1; otherwise where a face usually is. */
fun focusOrDefault(focus: Focus?): Focus = focus?.takeIf { it.x in UNIT && it.y in UNIT } ?: DEFAULT_FOCUS

/** The mode [this] asks for before anything downloads: as if every picture it names arrives whole, with alpha. */
fun PortraitSources.preferredMode(): PortraitMode = portraitPlanFor(this, everyPictureArrives(this)).mode

private fun isMaskFor(
    silhouette: PictureFacts?,
    cutout: PictureFacts?,
): Boolean {
    if (silhouette == null || cutout == null) return false
    val isTheSameSize = silhouette.widthPx == cutout.widthPx && silhouette.heightPx == cutout.heightPx
    return silhouette.hasAlpha && isTheSameSize
}

private fun everyPictureArrives(sources: PortraitSources): PortraitAvailability {
    val whole = PictureFacts(widthPx = 1, heightPx = 1, hasAlpha = true)
    return PortraitAvailability(
        silhouette = whole.takeIf { sources.silhouette != null },
        cutout = whole.takeIf { sources.cutout != null },
        original = whole.takeIf { sources.original != null },
    )
}

private val UNIT = 0f..1f
