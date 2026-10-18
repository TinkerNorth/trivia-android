// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.portrait

import com.tinkernorth.trivia.core.model.DEFAULT_FOCUS
import com.tinkernorth.trivia.core.model.Focus
import com.tinkernorth.trivia.core.model.PortraitMode
import com.tinkernorth.trivia.core.model.PortraitSources
import org.junit.Assert.assertEquals
import org.junit.Test

class PortraitDecisionsTest {
    private val focus = Focus(0.45f, 0.3f)
    private val everything = PortraitSources(SILHOUETTE, CUTOUT, ORIGINAL, credit = "Photo: NASA", focus = focus)
    private val allArrived = PortraitAvailability(silhouette = ALPHA_512, cutout = ALPHA_512, original = OPAQUE_1024)

    // ── Prepared ────────────────────────────────────────────────────────────

    @Test
    fun `a silhouette and a cutout of the same size, both with alpha, are drawn as the pack prepared them`() {
        assertEquals(PortraitPlan.Prepared(SILHOUETTE, CUTOUT), portraitPlanFor(everything, allArrived))
    }

    @Test
    fun `a silhouette that is missing, opaque or another size leaves the cutout to make the mask`() {
        val unusableSilhouettes = listOf(null, OPAQUE_512, ALPHA_512.copy(widthPx = 511), ALPHA_512.copy(heightPx = 600))
        for (silhouette in unusableSilhouettes) {
            val plan = portraitPlanFor(everything, allArrived.copy(silhouette = silhouette))
            assertEquals(silhouette.toString(), PortraitPlan.Derived(CUTOUT), plan)
        }
    }

    // ── Derived ─────────────────────────────────────────────────────────────

    @Test
    fun `a cutout alone makes its own mask`() {
        val cutoutOnly = PortraitSources(cutout = CUTOUT)
        assertEquals(PortraitPlan.Derived(CUTOUT), portraitPlanFor(cutoutOnly, PortraitAvailability(cutout = ALPHA_512)))
    }

    @Test
    fun `a cutout that is missing or opaque counts as no cutout, silhouette or not`() {
        for (cutout in listOf(null, OPAQUE_512)) {
            val plan = portraitPlanFor(everything, allArrived.copy(cutout = cutout))
            assertEquals(cutout.toString(), PortraitPlan.OnDevice(ORIGINAL, focus), plan)
        }
    }

    // ── On the device ───────────────────────────────────────────────────────

    @Test
    fun `an original photo alone is cut out on the device around the face`() {
        val originalOnly = PortraitSources(original = ORIGINAL, focus = focus)
        assertEquals(PortraitPlan.OnDevice(ORIGINAL, focus), portraitPlanFor(originalOnly, PortraitAvailability(original = OPAQUE_1024)))
    }

    @Test
    fun `an original photo without a focus is cut out around where a face usually is`() {
        val originalOnly = PortraitSources(original = ORIGINAL)
        val plan = portraitPlanFor(originalOnly, PortraitAvailability(original = OPAQUE_1024))
        assertEquals(PortraitPlan.OnDevice(ORIGINAL, DEFAULT_FOCUS), plan)
    }

    // ── Placeholder ─────────────────────────────────────────────────────────

    @Test
    fun `a portrait with nothing usable is a placeholder with no photo to reveal`() {
        val cases =
            listOf(
                PortraitSources() to PortraitAvailability(),
                everything to PortraitAvailability(),
                PortraitSources(silhouette = SILHOUETTE) to PortraitAvailability(silhouette = ALPHA_512),
                PortraitSources(original = ORIGINAL) to PortraitAvailability(),
            )
        for ((sources, availability) in cases) {
            assertEquals(sources.toString(), PortraitPlan.Placeholder(fallbackOriginal = null), portraitPlanFor(sources, availability))
        }
    }

    @Test
    fun `a failed cut-out on the device leaves a placeholder that reveals the original photo`() {
        val failed = PortraitAvailability(original = OPAQUE_1024, segmentationFailed = true)
        val plan = portraitPlanFor(PortraitSources(original = ORIGINAL, focus = focus), failed)
        assertEquals(PortraitPlan.Placeholder(fallbackOriginal = ORIGINAL), plan)
    }

    @Test
    fun `a failed cut-out on the device does not touch the pack's own pictures`() {
        val failed = allArrived.copy(segmentationFailed = true)
        assertEquals(PortraitPlan.Prepared(SILHOUETTE, CUTOUT), portraitPlanFor(everything, failed))
        assertEquals(PortraitPlan.Derived(CUTOUT), portraitPlanFor(everything, failed.copy(silhouette = null)))
    }

    @Test
    fun `a picture that arrived counts only when the pack names it`() {
        assertEquals(PortraitPlan.Placeholder(fallbackOriginal = null), portraitPlanFor(PortraitSources(), allArrived))
    }

    // ── When a way fails on the pictures themselves ─────────────────────────

    @Test
    fun `a silhouette that makes no mask leaves the cutout to make it`() {
        val left = allArrived.without(PortraitPlan.Prepared(SILHOUETTE, CUTOUT))

        assertEquals(PortraitPlan.Derived(CUTOUT), portraitPlanFor(everything, left))
    }

    @Test
    fun `a cutout that makes no mask leaves the original to cut out, silhouette or not`() {
        val left = allArrived.without(PortraitPlan.Derived(CUTOUT))

        assertEquals(PortraitPlan.OnDevice(ORIGINAL, focus), portraitPlanFor(everything, left))
    }

    @Test
    fun `failing all the way down ends at the placeholder with the original photo`() {
        var left = allArrived
        val tried = mutableListOf<PortraitPlan>()
        repeat(4) {
            val plan = portraitPlanFor(everything, left)
            tried += plan
            left = left.without(plan)
        }

        val expected =
            listOf(
                PortraitPlan.Prepared(SILHOUETTE, CUTOUT),
                PortraitPlan.Derived(CUTOUT),
                PortraitPlan.OnDevice(ORIGINAL, focus),
                PortraitPlan.Placeholder(fallbackOriginal = ORIGINAL),
            )
        assertEquals(expected, tried)
    }

    @Test
    fun `without an original, a cutout that makes no mask leaves the placeholder with nothing to reveal`() {
        val cutoutOnly = PortraitSources(cutout = CUTOUT)
        val left = PortraitAvailability(cutout = ALPHA_512).without(PortraitPlan.Derived(CUTOUT))

        assertEquals(PortraitPlan.Placeholder(fallbackOriginal = null), portraitPlanFor(cutoutOnly, left))
    }

    @Test
    fun `the placeholder never fails, so it rules nothing out`() {
        assertEquals(allArrived, allArrived.without(PortraitPlan.Placeholder(ORIGINAL)))
    }

    // ── Focus and modes ─────────────────────────────────────────────────────

    @Test
    fun `a focus counts only with both coordinates from 0 to 1`() {
        assertEquals(focus, focusOrDefault(focus))
        assertEquals(Focus(0f, 1f), focusOrDefault(Focus(0f, 1f)))
        val unusable = listOf(null, Focus(1.5f, 0.4f), Focus(0.5f, -0.1f), Focus(Float.NaN, 0.4f), Focus(0.5f, Float.POSITIVE_INFINITY))
        for (outside in unusable) {
            assertEquals(outside.toString(), DEFAULT_FOCUS, focusOrDefault(outside))
        }
    }

    @Test
    fun `each plan names its mode`() {
        val plans =
            listOf(
                PortraitPlan.Prepared(SILHOUETTE, CUTOUT),
                PortraitPlan.Derived(CUTOUT),
                PortraitPlan.OnDevice(ORIGINAL, focus),
                PortraitPlan.Placeholder(null),
            )
        assertEquals(PortraitMode.entries, plans.map(PortraitPlan::mode))
    }

    @Test
    fun `the preferred mode is the plan for pictures that all arrive`() {
        val cases =
            listOf(
                everything to PortraitMode.Prepared,
                PortraitSources(cutout = CUTOUT, original = ORIGINAL) to PortraitMode.Derived,
                PortraitSources(silhouette = SILHOUETTE, original = ORIGINAL) to PortraitMode.OnDevice,
                PortraitSources(original = ORIGINAL) to PortraitMode.OnDevice,
                PortraitSources(silhouette = SILHOUETTE) to PortraitMode.Placeholder,
                PortraitSources() to PortraitMode.Placeholder,
            )
        for ((sources, mode) in cases) {
            assertEquals(sources.toString(), mode, sources.preferredMode())
        }
    }

    private companion object {
        const val SILHOUETTE = "https://example.com/v1/media/armstrong-silhouette.png"
        const val CUTOUT = "https://example.com/v1/media/armstrong-cutout.webp"
        const val ORIGINAL = "https://example.com/v1/media/armstrong.jpg"
        val ALPHA_512 = PictureFacts(widthPx = 512, heightPx = 512, hasAlpha = true)
        val OPAQUE_512 = PictureFacts(widthPx = 512, heightPx = 512, hasAlpha = false)
        val OPAQUE_1024 = PictureFacts(widthPx = 1024, heightPx = 768, hasAlpha = false)
    }
}
