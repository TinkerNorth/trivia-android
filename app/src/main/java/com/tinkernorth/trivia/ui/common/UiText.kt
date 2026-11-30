// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.content.Context
import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import com.tinkernorth.trivia.R
import java.util.Date
import java.util.Locale

/**
 * Words for the screen as string resources and their arguments rather than as text, so mappers stay
 * pure and the Activity says them in its own language, which is the one the host picked even when it
 * differs from the device's. An argument may itself be a UiText, resolved first.
 */
sealed interface UiText {
    data class Res(
        @param:StringRes val id: Int,
        val args: List<Any> = emptyList(),
    ) : UiText

    // A count: the resource's form for [count], formatted with [args] (the count itself by default).
    data class Plural(
        @param:PluralsRes val id: Int,
        val count: Int,
        val args: List<Any> = listOf(count),
    ) : UiText

    // Text that arrives as it is shown, such as a pack's own title.
    data class Verbatim(
        val text: String,
    ) : UiText

    // [text] opening a sentence: its first letter capitalised, as the language capitalises it.
    data class SentenceStart(
        val text: UiText,
    ) : UiText

    data class ClockTime(
        val epochMs: Long,
    ) : UiText

    // A number of bytes, as the device writes file sizes ("250 MB").
    data class FileSize(
        val bytes: Long,
    ) : UiText
}

/** The parts of a status line, in order, separated by middle dots: "Question 12 of 60 · Answer". */
fun dotJoined(parts: List<UiText>): UiText = parts.reduce { line, part -> UiText.Res(R.string.dot_join, listOf(line, part)) }

/** Where a screen's words come from: its own resources, or in a test the strings files themselves. */
interface StringLookup {
    val locale: Locale

    fun string(
        @StringRes id: Int,
        vararg args: Any,
    ): String

    fun plural(
        @PluralsRes id: Int,
        count: Int,
        vararg args: Any,
    ): String

    fun clockTime(epochMs: Long): String

    fun fileSize(bytes: Long): String
}

/**
 * The words [this] stands for.
 *
 * Marker: a string's arguments are only known at run time, so they reach the lookup's vararg formatter
 * as an array, and the spread copies two or three references. A lookup taking a List instead would only
 * move the same spread into every lookup, down to the platform's own vararg getString.
 */
@Suppress("SpreadOperator")
fun UiText.resolve(lookup: StringLookup): String =
    when (this) {
        is UiText.Res -> lookup.string(id, *resolvedArgs(args, lookup))
        is UiText.Plural -> lookup.plural(id, count, *resolvedArgs(args, lookup))
        is UiText.Verbatim -> text
        is UiText.SentenceStart -> text.resolve(lookup).replaceFirstChar { it.titlecase(lookup.locale) }
        is UiText.ClockTime -> lookup.clockTime(epochMs)
        is UiText.FileSize -> lookup.fileSize(bytes)
    }

private fun resolvedArgs(
    args: List<Any>,
    lookup: StringLookup,
): Array<Any> = args.map { if (it is UiText) it.resolve(lookup) else it }.toTypedArray()

/** A screen's words from [context]'s resources, in the language they are configured for. */
class ContextStringLookup(
    private val context: Context,
) : StringLookup {
    override val locale: Locale get() = context.resources.configuration.locales[0]

    override fun string(
        id: Int,
        vararg args: Any,
    ): String = context.getString(id, *args)

    override fun plural(
        id: Int,
        count: Int,
        vararg args: Any,
    ): String = context.resources.getQuantityString(id, count, *args)

    override fun clockTime(epochMs: Long): String = DateFormat.getTimeFormat(context).format(Date(epochMs))

    override fun fileSize(bytes: Long): String = Formatter.formatShortFileSize(context, bytes)
}
