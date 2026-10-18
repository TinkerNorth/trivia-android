// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.model.RoundKey

/** The icon on a round's chip, or null for a round whose chip has a label alone. */
fun roundIconOf(round: RoundKey): Int? =
    when (round) {
        RoundKey.Standard -> R.drawable.ic_round_standard
        RoundKey.OddOneOut -> R.drawable.ic_round_odd_one_out
        RoundKey.WhereInTheWorld -> R.drawable.ic_round_where_in_the_world
        RoundKey.WhoSaidIt -> R.drawable.ic_round_who_said_it
        RoundKey.TrueFalse -> R.drawable.ic_round_true_false
        RoundKey.FinishTheLine -> R.drawable.ic_round_finish_the_line
        RoundKey.MixedUpTitle -> R.drawable.ic_round_mixed_up_title
        RoundKey.Emoji,
        RoundKey.MysteryStar,
        -> null
    }

/** The chip label of a round. */
fun roundLabelOf(round: RoundKey): Int =
    when (round) {
        RoundKey.Standard -> R.string.slide_round_standard
        RoundKey.OddOneOut -> R.string.slide_round_odd_one_out
        RoundKey.WhereInTheWorld -> R.string.slide_round_where_in_the_world
        RoundKey.WhoSaidIt -> R.string.slide_round_who_said_it
        RoundKey.TrueFalse -> R.string.slide_round_true_false
        RoundKey.FinishTheLine -> R.string.slide_round_finish_the_line
        RoundKey.MixedUpTitle -> R.string.slide_round_mixed_up_title
        RoundKey.Emoji -> R.string.slide_round_emoji
        RoundKey.MysteryStar -> R.string.slide_round_mystery_star
    }
