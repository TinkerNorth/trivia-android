// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.portrait

import android.util.Log
import com.tinkernorth.trivia.core.model.PortraitMode
import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.portrait.PortraitAvailability
import com.tinkernorth.trivia.core.portrait.PortraitPlan
import com.tinkernorth.trivia.core.portrait.portraitPlanFor
import com.tinkernorth.trivia.core.portrait.without
import com.tinkernorth.trivia.core.session.StoredPortrait
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A session folder as a portrait sees it: the name each picture that arrived was kept as, by URL, and
 * the file a name stands for in the folder, where a portrait writes files of its own.
 */
class PortraitFolder(
    private val kept: Map<String, String>,
    private val fileOf: (String) -> File,
) {
    /** The name the picture at [url] was kept as, or null when it did not arrive. */
    fun nameOf(url: String): String? = kept[url]

    /** The picture at [url] as it was kept, or null when it did not arrive. */
    fun pictureAt(url: String): File? = nameOf(url)?.let(fileOf)

    /** The file called [name] in the folder. */
    fun fileNamed(name: String): File = fileOf(name)
}

/**
 * Makes each mystery star's portrait while a pack is prepared, the first way down the contract's order
 * (docs/api.md, Portrait) that its pictures allow: the pack's silhouette as the mask beside its cutout,
 * the cutout's own transparency as the mask, the original photo cut out on this device, or the
 * placeholder. A way that fails on the pictures themselves (a mask with no shape, a silhouette that is
 * not the cutout's size, a cut-out that fails) rules out what it needed, and the next way is tried; the
 * placeholder never fails. Masks are written as "<question id>.mask.png" in the session folder.
 */
@Singleton
class PortraitMaker
    @Inject
    constructor(
        private val masks: MaskGateway,
        private val segmentation: SegmentationGateway,
    ) {
        /**
         * [star]'s portrait from the pictures that [arrived] in [folder]. Cancellable between ways. BLOCKS
         * while it reads and writes pictures: call it on the IO dispatcher.
         */
        suspend fun portraitOf(
            star: Question.MysteryStar,
            arrived: PortraitAvailability,
            folder: PortraitFolder,
        ): StoredPortrait {
            var availability = arrived
            while (true) {
                currentCoroutineContext().ensureActive()
                val plan = portraitPlanFor(star.portrait, availability)
                made(star.id, plan, folder)?.let { return it }
                Log.w(TAG, "${star.id}: the ${plan.mode} portrait could not be made, so the next way is tried")
                availability = availability.without(plan)
            }
        }

        /** Frees what cutting out on the device holds; called once when a preparation ends, however it ends. */
        fun release() = segmentation.release()

        private suspend fun made(
            id: String,
            plan: PortraitPlan,
            folder: PortraitFolder,
        ): StoredPortrait? =
            when (plan) {
                is PortraitPlan.Prepared -> prepared(id, plan, folder)
                is PortraitPlan.Derived -> derived(id, plan, folder)
                is PortraitPlan.OnDevice -> cutOut(id, plan, folder)
                is PortraitPlan.Placeholder -> StoredPortrait(PortraitMode.Placeholder, reveal = plan.fallbackOriginal?.let(folder::nameOf))
            }

        // The silhouette's shape stands where the cutout appears on the answer, so the two must be one
        // picture size; only then is the silhouette's transparency made into the mask.
        private fun prepared(
            id: String,
            plan: PortraitPlan.Prepared,
            folder: PortraitFolder,
        ): StoredPortrait? {
            val silhouette = folder.pictureAt(plan.silhouette) ?: return null
            val cutout = folder.pictureAt(plan.cutout) ?: return null
            val size = masks.sizeOf(silhouette)
            if (size == null || size != masks.sizeOf(cutout) || !masks.hasShape(cutout)) return null
            val mask = folder.fileNamed("$id$MASK_SUFFIX")
            if (!masks.writeMask(silhouette, mask)) return null
            return StoredPortrait(PortraitMode.Prepared, mask = mask.name, reveal = folder.nameOf(plan.cutout))
        }

        private fun derived(
            id: String,
            plan: PortraitPlan.Derived,
            folder: PortraitFolder,
        ): StoredPortrait? {
            val cutout = folder.pictureAt(plan.cutout) ?: return null
            val mask = folder.fileNamed("$id$MASK_SUFFIX")
            if (!masks.writeMask(cutout, mask)) return null
            return StoredPortrait(PortraitMode.Derived, mask = mask.name, reveal = folder.nameOf(plan.cutout))
        }

        private suspend fun cutOut(
            id: String,
            plan: PortraitPlan.OnDevice,
            folder: PortraitFolder,
        ): StoredPortrait? {
            val original = folder.pictureAt(plan.original) ?: return null
            val target = PortraitFiles(folder.fileNamed("$id$MASK_SUFFIX"), folder.fileNamed("$id$CUTOUT_SUFFIX"))
            if (!segmentation.cutOut(original, plan.focus, target)) return null
            return StoredPortrait(PortraitMode.OnDevice, mask = target.mask.name, reveal = target.cutout.name)
        }
    }

private const val TAG = "PortraitMaker"

// A portrait's own files: its question's id, then which file it is.
private const val MASK_SUFFIX = ".mask.png"
private const val CUTOUT_SUFFIX = ".cutout.png"
