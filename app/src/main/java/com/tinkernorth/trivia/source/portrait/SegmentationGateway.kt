// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.portrait

import com.tinkernorth.trivia.core.model.Focus
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Where a portrait cut out on the device goes, both as PNG: the person's shape as transparency, and the cutout. */
data class PortraitFiles(
    val mask: File,
    val cutout: File,
)

/**
 * On-device image segmentation, the boundary preparation goes through to cut a mystery star out of an
 * ordinary photo when the pack sends no cutout.
 */
interface SegmentationGateway {
    /**
     * Cuts the person in [original] out, around the face at [focus], into [target]. False when it could
     * not, or when the result failed the quality gate: the portrait is then drawn as a placeholder.
     */
    suspend fun cutOut(
        original: File,
        focus: Focus,
        target: PortraitFiles,
    ): Boolean

    /** Frees whatever cutting out holds; called once when a preparation ends, however it ends. */
    fun release()
}

/** Cuts nothing out, so every portrait that would need it is drawn as a placeholder. */
@Singleton
class NoSegmentationGateway
    @Inject
    constructor() : SegmentationGateway {
        override suspend fun cutOut(
            original: File,
            focus: Focus,
            target: PortraitFiles,
        ): Boolean = false

        override fun release() = Unit
    }
