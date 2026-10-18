// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.model.PortraitMode
import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.portrait.focusOrDefault
import com.tinkernorth.trivia.core.session.StoredPortrait
import com.tinkernorth.trivia.ui.common.UiText
import java.io.File

/**
 * The question slide of [question]: the line that says how many clues follow, the clues numbered
 * from 1, hardest first, and the medallion: the star's silhouette when preparation made a mask for
 * its [portrait], else a question mark alone. [fileNamed] finds a session file by name.
 */
fun starQuestionOf(
    question: Question.MysteryStar,
    portrait: StoredPortrait?,
    fileNamed: (String) -> File?,
): SlideContent.StarQuestion =
    SlideContent.StarQuestion(
        lead = UiText.Res(leadOf(question.clues.size)),
        clues = question.clues.mapIndexed { index, clue -> Clue(number = (index + 1).toString(), text = clue) },
        picture = silhouetteOf(question, portrait, fileNamed),
    )

/**
 * The answer slide of [question]: the star's name, the reveal line and the fun fact when there are,
 * the portrait's credit when it has one, and the medallion: the cutout on the disc, a placeholder's
 * original photo filling it, or the star's initials when no picture of them arrived.
 */
fun starAnswerOf(
    question: Question.MysteryStar,
    portrait: StoredPortrait?,
    fileNamed: (String) -> File?,
): SlideContent.StarAnswer =
    SlideContent.StarAnswer(
        name = question.name,
        reveal = question.reveal,
        funFact = question.common.funFact,
        picture = revealOf(question, portrait, fileNamed),
        credit = question.portrait.credit,
    )

/**
 * The initials of [name] for a medallion with no picture: the first letter or digit of each of its
 * first two words that have one, in capitals ("Neil Armstrong" is "NA", "Zendaya" is "Z"); empty for a
 * name of neither.
 */
fun initialsOf(name: String): String =
    name
        .split(WHITESPACE)
        .mapNotNull(::firstLetterOrDigit)
        .take(MAX_INITIALS)
        .joinToString("") { codePoint -> String(Character.toChars(Character.toUpperCase(codePoint))) }

/** The file [this] picture draws, or null for a question mark or initials. */
val StarPicture.file: File?
    get() =
        when (this) {
            is StarPicture.Silhouette -> mask
            is StarPicture.Cutout -> file
            is StarPicture.Photo -> file
            StarPicture.Unknown, is StarPicture.Initials -> null
        }

// The mask preparation made for the portrait, whatever made it; a placeholder has none.
private fun silhouetteOf(
    question: Question.MysteryStar,
    portrait: StoredPortrait?,
    fileNamed: (String) -> File?,
): StarPicture {
    if (portrait == null || portrait.mode == PortraitMode.Placeholder) return StarPicture.Unknown
    val mask = portrait.mask?.let(fileNamed) ?: return StarPicture.Unknown
    return StarPicture.Silhouette(mask, focusOrDefault(question.portrait.focus))
}

// A cut-out portrait stands on the disc; a placeholder's original photo is a photo, which fills it.
private fun revealOf(
    question: Question.MysteryStar,
    portrait: StoredPortrait?,
    fileNamed: (String) -> File?,
): StarPicture {
    val file = portrait?.reveal?.let(fileNamed) ?: return StarPicture.Initials(initialsOf(question.name))
    val focus = focusOrDefault(question.portrait.focus)
    return if (portrait.mode == PortraitMode.Placeholder) StarPicture.Photo(file, focus) else StarPicture.Cutout(file, focus)
}

// A mystery star has 1 to 3 clues (docs/api.md), and the line says how many in words.
private fun leadOf(clues: Int): Int =
    when (clues) {
        1 -> R.string.slide_star_lead_one
        2 -> R.string.slide_star_lead_two
        else -> R.string.slide_star_lead_three
    }

// The first letter or digit of [word], as a code point, so a letter outside the BMP stays whole.
private fun firstLetterOrDigit(word: String): Int? {
    var index = 0
    while (index < word.length) {
        val codePoint = word.codePointAt(index)
        if (Character.isLetterOrDigit(codePoint)) return codePoint
        index += Character.charCount(codePoint)
    }
    return null
}

private val WHITESPACE = Regex("\\s+")

private const val MAX_INITIALS = 2
