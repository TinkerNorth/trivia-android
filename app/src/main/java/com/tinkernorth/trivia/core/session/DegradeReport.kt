// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.session

import com.tinkernorth.trivia.core.media.ImageHeader
import com.tinkernorth.trivia.core.model.ParseReport
import com.tinkernorth.trivia.core.model.SkipReason
import kotlinx.serialization.Serializable

/**
 * What a session lost while it was prepared, counted the way docs/api.md's Ready line counts it, and
 * the way check_trivia_server.py prints it. Stored in assets.json: add fields, never rename one.
 */
@Serializable
data class DegradeReport(
    // Questions skipped for a type this version of the app does not know.
    val unknownTypeQuestions: Int = 0,
    // Questions skipped for any other reason.
    val unreadableQuestions: Int = 0,
    // Pictures the pack uses that did not arrive whole, once per URL.
    val failedPictures: Int = 0,
    // The pack's own track did not arrive, so the bundled one plays.
    val musicFailed: Boolean = false,
    // A theme font did not arrive, so the app's own fonts are used.
    val fontsFailed: Boolean = false,
    // Emoji questions shown as text that this device's fonts cannot fully draw; not part of the Ready line.
    val emojiWithoutGlyphs: Int = 0,
    // Mystery stars whose original photo arrived but that this device could not cut out, or whose cut-out
    // missed the quality gate, so they show the placeholder; not part of the Ready line, which
    // check_trivia_server.py mirrors without a device to try.
    val portraitsNotCutOut: Int = 0,
)

/** One part of the Ready line ("Ready. 3 questions need a newer version of Trivia and …"), in its order. */
sealed interface ReadyLinePart {
    data class NeedNewerApp(
        val questions: Int,
    ) : ReadyLinePart

    data class Unreadable(
        val questions: Int,
    ) : ReadyLinePart

    data class PicturesMissing(
        val pictures: Int,
    ) : ReadyLinePart

    data object MusicMissing : ReadyLinePart

    data object FontsMissing : ReadyLinePart
}

/** What became of one file a session downloads. */
sealed interface MediaOutcome {
    /** It arrived and passed its checks, as [fileName] in the session folder; [image] for a picture. */
    data class Kept(
        val fileName: String,
        val image: ImageHeader? = null,
    ) : MediaOutcome

    /** It failed to download, broke a limit, or its first bytes were not what its use needs. */
    data object Missing : MediaOutcome
}

/** The parts of the Ready line [report] calls for, in docs/api.md's order; none for a whole pack. */
fun readyLineParts(report: DegradeReport): List<ReadyLinePart> =
    listOfNotNull(
        report.unknownTypeQuestions.takeIf { it > 0 }?.let(ReadyLinePart::NeedNewerApp),
        report.unreadableQuestions.takeIf { it > 0 }?.let(ReadyLinePart::Unreadable),
        report.failedPictures.takeIf { it > 0 }?.let(ReadyLinePart::PicturesMissing),
        ReadyLinePart.MusicMissing.takeIf { report.musicFailed },
        ReadyLinePart.FontsMissing.takeIf { report.fontsFailed },
    )

/**
 * The report of a session whose pack read as [parse] and whose [media] came to [outcomes] (by URL). A
 * picture counts as missing once however often it is used, and so does a silhouette or cutout that
 * arrived without transparency. [emojiWithoutGlyphs] and [portraitsNotCutOut] are what the device
 * itself found, counted by the caller.
 */
fun degradeReportOf(
    parse: ParseReport,
    media: List<MediaFile>,
    outcomes: Map<String, MediaOutcome>,
    emojiWithoutGlyphs: Int,
    portraitsNotCutOut: Int = 0,
): DegradeReport {
    val unknownType = parse.skipped.count { it.reason == SkipReason.UnknownType }
    val missing = media.filterNot { isUsable(it, outcomes[it.url]) }
    return DegradeReport(
        unknownTypeQuestions = unknownType,
        unreadableQuestions = parse.skipped.size - unknownType,
        failedPictures = missing.count { it.kind == MediaKind.Image },
        musicFailed = missing.any { it.kind == MediaKind.Audio },
        fontsFailed = missing.any { it.kind == MediaKind.Font },
        emojiWithoutGlyphs = emojiWithoutGlyphs,
        portraitsNotCutOut = portraitsNotCutOut,
    )
}

/** Whether [file] arrived as its uses need it: kept, and with transparency where a portrait needs it. */
fun isUsable(
    file: MediaFile,
    outcome: MediaOutcome?,
): Boolean {
    val kept = outcome as? MediaOutcome.Kept ?: return false
    return file.kind.accepts(kept.fileName) && (!file.needsAlpha || kept.image?.hasAlpha == true)
}
