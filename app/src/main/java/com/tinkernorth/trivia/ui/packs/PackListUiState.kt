// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.packs

import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.model.PackEntry
import com.tinkernorth.trivia.source.catalog.CatalogProblem
import com.tinkernorth.trivia.source.catalog.CatalogState
import com.tinkernorth.trivia.ui.common.UiText
import com.tinkernorth.trivia.ui.common.dotJoined
import java.util.Locale

/**
 * What the pack list shows, and the question it is asking: whether to replace the trivia kept for later
 * with the pack just picked.
 */
data class PackListUiState(
    val content: PackListContent = PackListContent.Loading,
    val replace: ReplaceRequest? = null,
)

/** The pack with [packId] was picked while the trivia of [keptTitle] is kept for later. */
data class ReplaceRequest(
    val packId: String,
    val keptTitle: String,
)

sealed interface PackListContent {
    // The catalog is on its way.
    data object Loading : PackListContent

    /** The packs, in the order to list them; [stale] when the server failed and this is the last list read from it. */
    data class Ready(
        val cards: List<PackCard>,
        val stale: Boolean,
    ) : PackListContent

    /** The server lists no packs; [stale] as in [Ready]. */
    data class Empty(
        val stale: Boolean,
    ) : PackListContent

    /**
     * Nothing to show, and why. Retry is offered only where trying again can help, and the default
     * server only when another one is in use.
     */
    data class Failed(
        val message: UiText,
        val canRetry: Boolean,
        val canUseDefault: Boolean,
    ) : PackListContent
}

/** One pack as its card shows it. */
data class PackCard(
    val id: String,
    val title: String,
    val description: String?,
    // "Ages 6 and up · 12 questions · French": whichever of the three the server gives.
    val details: UiText?,
    val cover: String?,
    // Whether the card keeps room for a cover: when any pack in the list has one, so the cards line up,
    // and a server without covers shows no empty frames.
    val coverSpace: Boolean,
    // False for a pack that needs a newer version of the app: listed, but it cannot be played.
    val playable: Boolean,
)

/**
 * The pack list for the catalog in [state]. [language] is the one the app is shown in: its packs come
 * first and only other languages are named on a card.
 */
fun packListContentOf(
    state: CatalogState,
    serverIsDefault: Boolean,
    language: Locale,
): PackListContent =
    when (state) {
        CatalogState.Idle, CatalogState.Loading -> PackListContent.Loading
        is CatalogState.Ready ->
            if (state.catalog.packs.isEmpty()) {
                PackListContent.Empty(state.stale)
            } else {
                PackListContent.Ready(packCardsOf(state.catalog.packs, language), state.stale)
            }
        is CatalogState.Failed ->
            PackListContent.Failed(
                message = catalogProblemMessageOf(state.problem),
                canRetry = state.problem != CatalogProblem.NeedsNewerApp,
                canUseDefault = !serverIsDefault,
            )
    }

/**
 * The cards for [entries]: packs in [language] first, then packs that do not say their language, then
 * the rest, each group in the catalog's own order.
 */
fun packCardsOf(
    entries: List<PackEntry>,
    language: Locale,
): List<PackCard> {
    val coverSpace = entries.any { it.cover != null }
    return entries.sortedBy { languageRankOf(it.language, language) }.map { packCardOf(it, language, coverSpace) }
}

/** What the host is told when the catalog cannot be shown this way (docs/api.md, "Responses"). */
fun catalogProblemMessageOf(problem: CatalogProblem): UiText =
    UiText.Res(
        when (problem) {
            CatalogProblem.NoTriviaFound -> R.string.packs_failed_no_trivia
            CatalogProblem.AccessRefused -> R.string.packs_failed_access_refused
            CatalogProblem.Unreachable -> R.string.packs_failed_unreachable
            CatalogProblem.InsecureConnection -> R.string.packs_failed_insecure
            CatalogProblem.NeedsNewerApp -> R.string.packs_failed_needs_newer_app
            CatalogProblem.NotACatalog -> R.string.packs_failed_not_a_catalog
            CatalogProblem.LocalNetworkPermissionNeeded -> R.string.packs_failed_local_network
            CatalogProblem.UnexpectedResponse -> R.string.packs_failed_unexpected
        },
    )

/**
 * The name of the language [tag] stands for, written in [language] and capitalised as a label
 * ("French"), or null when it is [language] itself, or no language the device can name.
 */
fun languageLabelOf(
    tag: String?,
    language: Locale,
): String? {
    if (tag == null || isSameLanguage(tag, language)) return null
    val locale = Locale.forLanguageTag(tag)
    val name = locale.getDisplayName(language)
    // A code the device has no name for comes back as itself.
    if (name.isBlank() || name.equals(locale.toLanguageTag(), ignoreCase = true)) return null
    return name.replaceFirstChar { it.titlecase(language) }
}

private fun packCardOf(
    entry: PackEntry,
    language: Locale,
    coverSpace: Boolean,
): PackCard =
    PackCard(
        id = entry.id,
        title = entry.title,
        description = entry.description,
        details = detailsOf(entry, language),
        cover = entry.cover,
        coverSpace = coverSpace,
        playable = !entry.disabled,
    )

private fun detailsOf(
    entry: PackEntry,
    language: Locale,
): UiText? {
    val parts =
        listOfNotNull(
            entry.audience?.let(UiText::Verbatim),
            entry.questionCount?.let { UiText.Plural(R.plurals.packs_questions, it) },
            languageLabelOf(entry.language, language)?.let(UiText::Verbatim),
        )
    return if (parts.isEmpty()) null else dotJoined(parts)
}

// Compared by language alone: a pack in pt-BR is in the language of a device set to pt-PT.
private fun isSameLanguage(
    tag: String,
    language: Locale,
): Boolean = Locale.forLanguageTag(tag).language == language.language

private fun languageRankOf(
    tag: String?,
    language: Locale,
): Int =
    when {
        tag == null -> RANK_UNKNOWN_LANGUAGE
        isSameLanguage(tag, language) -> RANK_HOST_LANGUAGE
        else -> RANK_OTHER_LANGUAGE
    }

private const val RANK_HOST_LANGUAGE = 0
private const val RANK_UNKNOWN_LANGUAGE = 1
private const val RANK_OTHER_LANGUAGE = 2
