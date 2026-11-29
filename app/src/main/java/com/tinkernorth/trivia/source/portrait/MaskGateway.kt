// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.portrait

import java.io.File

/** A picture's size in pixels, as its decoder reads it. */
data class PictureSize(
    val widthPx: Int,
    val heightPx: Int,
)

/**
 * The boundary preparation reads a portrait's pictures through to make its mask: the picture whose
 * transparency is the mystery star's silhouette, painted in the theme's silhouette colour only when a
 * slide draws it. Every method BLOCKS: call it on the IO dispatcher.
 */
interface MaskGateway {
    /** [picture]'s size as its decoder reads it, or null when it is not a picture that decodes. */
    fun sizeOf(picture: File): PictureSize?

    fun hasShape(picture: File): Boolean

    /**
     * Writes the shape [picture]'s transparency outlines to [mask], whole or not at all: a PNG of the
     * picture's alpha on black, at most 1024 pixels a side. False, with nothing written, when the
     * picture does not decode, has no transparency, or its transparency outlines no shape
     * (outlinesAShape).
     */
    fun writeMask(
        picture: File,
        mask: File,
    ): Boolean
}
