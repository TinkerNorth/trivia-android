// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.packs

import androidx.annotation.StringRes
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.model.PackEntry
import com.tinkernorth.trivia.source.catalog.BundledPack
import com.tinkernorth.trivia.source.catalog.CatalogProblem
import com.tinkernorth.trivia.source.catalog.CatalogState
import com.tinkernorth.trivia.source.session.SavedPackQuality
import com.tinkernorth.trivia.source.session.SavedPackStore
import com.tinkernorth.trivia.ui.common.UiText
import com.tinkernorth.trivia.ui.common.dotJoined
import java.util.Locale

/** The starter stays available under every server state, including the first load. */
data class PackListUiState(
    val content: PackListContent,
    val starter: PackCard,
    val savedOnly: List<PackCard>,
    val source: UiText,
    val problem: UiText?,
    val replace: ReplaceRequest?,
) {
    val cards: List<PackCard> get() = listOf(starter) + savedOnly + (content as? PackListContent.Ready)?.cards.orEmpty()
}

data class ShowRequest(
    val packId: String,
    val catalogUrl: String,
    val movieStartsAtMs: Long,
)

data class ReplaceRequest(
    val show: ShowRequest,
    val keptTitle: String,
)

// A server ID cannot contain a colon. Even a remote pack called movie-night-mix remains a separate choice.
internal const val STARTER_ID = "app:starter"

internal fun savedRowId(key: String): String = "app:saved:$key"

internal fun savedCards(
    entries: List<PackEntry>,
    listed: List<PackEntry>,
    catalogUrl: String,
    saved: Map<String, SavedPackQuality>,
    language: Locale,
): List<PackCard> {
    val listedKeys = listed.mapTo(mutableSetOf()) { SavedPackStore.key(catalogUrl, it) }
    return entries.mapNotNull { entry ->
        val key = SavedPackStore.key(catalogUrl, entry)
        val quality = saved[key]
        if (quality == null || key in listedKeys) {
            null
        } else {
            packCardOf(entry, language, coverSpace = false, catalogUrl, quality).copy(id = savedRowId(key))
        }
    }
}

internal fun starterCard(language: Locale): PackCard =
    packCardOf(BundledPack.entry, language, coverSpace = false, catalogUrl = "")
        .copy(id = STARTER_ID, availability = R.string.pack_included)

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
    @param:StringRes val availability: Int,
    val catalogUrl: String,
)

/**
 * The pack list for the catalog in [state]. [language] is the one the app is shown in: its packs come
 * first and only other languages are named on a card.
 */
fun packListContentOf(
    state: CatalogState,
    serverIsDefault: Boolean,
    language: Locale,
    catalogUrl: String = "",
    saved: Map<String, SavedPackQuality> = emptyMap(),
): PackListContent =
    when (state) {
        CatalogState.Idle, CatalogState.Loading -> PackListContent.Loading
        is CatalogState.Ready ->
            if (state.catalog.packs.isEmpty()) {
                PackListContent.Empty(state.stale)
            } else {
                val entries = state.catalog.packs
                val coverSpace = entries.any { it.cover != null }
                val cards =
                    entries.sortedBy { languageRankOf(it.language, language) }.map { entry ->
                        val quality = saved[SavedPackStore.key(catalogUrl, entry)]
                        packCardOf(entry, language, coverSpace, catalogUrl, quality, state.stale)
                    }
                PackListContent.Ready(cards, state.stale)
            }
        is CatalogState.Failed ->
            PackListContent.Failed(
                message = catalogProblemMessageOf(state.problem),
                canRetry = state.problem != CatalogProblem.NeedsNewerApp,
                canUseDefault = !serverIsDefault,
            )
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
    catalogUrl: String,
    saved: SavedPackQuality? = null,
    stale: Boolean = false,
): PackCard =
    PackCard(
        id = entry.id,
        title = entry.title,
        description = entry.description,
        details = detailsOf(entry, language),
        cover = entry.cover,
        coverSpace = coverSpace,
        catalogUrl = catalogUrl,
        playable = !entry.disabled && (!stale || saved != null),
        availability =
            when {
                entry.disabled -> R.string.packs_needs_newer_app
                saved == SavedPackQuality.Prepared -> R.string.pack_offline
                saved == SavedPackQuality.Questions -> R.string.pack_questions_saved
                stale -> R.string.pack_needs_connection
                else -> R.string.pack_download
            },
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
