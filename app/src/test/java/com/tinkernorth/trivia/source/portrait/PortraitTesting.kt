// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.portrait

import com.tinkernorth.trivia.core.media.sniffImage
import com.tinkernorth.trivia.core.model.Focus
import java.io.File

/** Fails every portrait, as a device the segmentation runtime cannot run on does, or cuts each one out when told to. */
internal class FakeSegmentation(
    private val succeeds: Boolean = false,
    private val onRelease: () -> Unit = {},
) : SegmentationGateway {
    val asked = mutableListOf<Pair<File, Focus>>()
    var released = 0

    override suspend fun cutOut(
        original: File,
        focus: Focus,
        target: PortraitFiles,
    ): Boolean {
        asked += original to focus
        if (succeeds) {
            target.mask.writeBytes(original.readBytes())
            target.cutout.writeBytes(original.readBytes())
        }
        return succeeds
    }

    override fun release() {
        onRelease()
        released += 1
    }
}

/**
 * Masks by file name: [sizes] are what the decoder would read, and only the pictures named in [shapes]
 * have transparency that outlines one. Keeps which picture each mask was made from.
 */
internal class FakeMasks(
    private val sizes: Map<String, PictureSize> = emptyMap(),
    private val shapes: Set<String> = emptySet(),
) : MaskGateway {
    val written = mutableListOf<Pair<String, String>>()

    override fun sizeOf(picture: File): PictureSize? = sizes[picture.name]

    override fun hasShape(picture: File): Boolean = picture.name in shapes

    override fun writeMask(
        picture: File,
        mask: File,
    ): Boolean {
        if (picture.name !in shapes) return false
        mask.writeText("mask of ${picture.name}")
        written += picture.name to mask.name
        return true
    }
}

/**
 * Masks as far as a picture's first bytes tell, for preparing real packs on the JVM, where the platform's
 * decoder is missing: the size its header gives, and a shape wherever it has transparency. The mask
 * written is a copy of the picture.
 */
internal class HeaderMasks : MaskGateway {
    override fun hasShape(picture: File): Boolean = headerOf(picture)?.hasAlpha == true

    override fun sizeOf(picture: File): PictureSize? = headerOf(picture)?.let { PictureSize(it.widthPx, it.heightPx) }

    override fun writeMask(
        picture: File,
        mask: File,
    ): Boolean {
        if (headerOf(picture)?.hasAlpha != true) return false
        picture.copyTo(mask, overwrite = true)
        return true
    }

    private fun headerOf(picture: File) = if (picture.isFile) sniffImage(picture.readBytes()) else null
}
