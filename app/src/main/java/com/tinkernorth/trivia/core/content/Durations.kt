// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.content

import com.tinkernorth.trivia.core.model.SlideSeconds

/** How long each slide shows when a pack does not say. */
const val DEFAULT_SLIDE_SECONDS = 30

/** The shortest and longest slide a pack, a question or the host may ask for. */
const val MIN_SLIDE_SECONDS = 5
const val MAX_SLIDE_SECONDS = 300

/** A pack's durations when it sets none. */
val DEFAULT_PACK_SECONDS = SlideSeconds(question = DEFAULT_SLIDE_SECONDS, answer = DEFAULT_SLIDE_SECONDS)

/** Whether a pack or a question may ask for [seconds]: a whole number from 5 to 300; any other is ignored. */
fun isValidSlideSeconds(seconds: Int): Boolean = seconds in MIN_SLIDE_SECONDS..MAX_SLIDE_SECONDS
