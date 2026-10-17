// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.model

/** A multiple choice question's round, which sets its chip and colour. An unknown round plays as [Standard]. */
enum class Round(
    val wireName: String,
    val key: RoundKey,
) {
    Standard("standard", RoundKey.Standard),
    OddOneOut("odd_one_out", RoundKey.OddOneOut),
    WhereInTheWorld("where_in_the_world", RoundKey.WhereInTheWorld),
    WhoSaidIt("who_said_it", RoundKey.WhoSaidIt),
}

/**
 * The fields every question has, whatever its type. [image] is an absolute URL; the seconds are the
 * question's own durations, null where the pack's apply.
 */
data class QuestionCommon(
    val id: String,
    val funFact: String? = null,
    val movie: String? = null,
    val image: String? = null,
    val questionSeconds: Int? = null,
    val answerSeconds: Int? = null,
)

/** A question that passed every rule of its type (docs/api.md, Questions). Text is at most its limit. */
sealed interface Question {
    val common: QuestionCommon

    // The theme key for the question's chip and glow colours.
    val roundKey: RoundKey

    val id: String get() = common.id

    data class MultipleChoice(
        override val common: QuestionCommon,
        val round: Round,
        val prompt: String,
        // 2 to 4 distinct options, labelled A to D in this order; the app never shuffles them.
        val options: List<String>,
        val answer: Int,
    ) : Question {
        override val roundKey: RoundKey get() = round.key
    }

    data class TrueFalse(
        override val common: QuestionCommon,
        val statement: String,
        val answer: Boolean,
    ) : Question {
        override val roundKey: RoundKey get() = RoundKey.TrueFalse
    }

    data class FinishTheLine(
        override val common: QuestionCommon,
        // Holds the blank, four underscores in a row, exactly once.
        val line: String,
        val answer: String,
        // The pack's full line, else [line] with the blank replaced by [answer].
        val fullLine: String,
        val speaker: String?,
    ) : Question {
        override val roundKey: RoundKey get() = RoundKey.FinishTheLine
    }

    data class MixedUpTitle(
        override val common: QuestionCommon,
        val title: String,
        val hint: String?,
        // The pack's own tiles, only when they are a valid mix of [title]; otherwise the app mixes them.
        val scrambled: String?,
    ) : Question {
        override val roundKey: RoundKey get() = RoundKey.MixedUpTitle
    }

    data class Emoji(
        override val common: QuestionCommon,
        val emoji: String,
        // 1 to 8 absolute URLs that replace the emoji text when all of them download, or none.
        val images: List<String>,
        val answer: String,
    ) : Question {
        override val roundKey: RoundKey get() = RoundKey.Emoji
    }

    data class MysteryStar(
        override val common: QuestionCommon,
        val name: String,
        // 1 to 3 clues, hardest first.
        val clues: List<String>,
        val reveal: String?,
        val portrait: PortraitSources,
    ) : Question {
        override val roundKey: RoundKey get() = RoundKey.MysteryStar
    }
}
