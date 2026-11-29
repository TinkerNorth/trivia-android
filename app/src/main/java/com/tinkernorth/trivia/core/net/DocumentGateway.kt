// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.net

import com.tinkernorth.trivia.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** How long the app waits before its one automatic retry of a document (docs/api.md, "Responses"). */
const val DOCUMENT_RETRY_DELAY_MS = 2_000L

/**
 * Fetches the JSON documents a server holds, the catalog and the packs, at most 2 MB each, on the IO
 * dispatcher and with the one automatic retry the contract promises: when the first reply is a failure
 * that may pass (a 408, a 429, a 5xx, a timeout or a dropped connection), the request is made once more
 * after 2 seconds, and the second reply stands, whatever it is. Media get no retry: a file that fails
 * only degrades a slide.
 */
@Singleton
class DocumentGateway internal constructor(
    private val client: TriviaHttpClient,
    private val io: CoroutineDispatcher,
    private val pause: suspend (Long) -> Unit,
) {
    @Inject
    constructor(
        client: TriviaHttpClient,
        @IoDispatcher io: CoroutineDispatcher,
    ) : this(client, io, ::delay)

    /** The document at [url]. With a [validator], a 304 reply means the copy saved with it is still current. */
    suspend fun fetch(
        url: String,
        validator: DocumentValidator? = null,
    ): DocumentReply {
        val first = fetchOnce(url, validator)
        if (first.failure?.isTransient != true) return first
        pause(DOCUMENT_RETRY_DELAY_MS)
        return fetchOnce(url, validator)
    }

    private suspend fun fetchOnce(
        url: String,
        validator: DocumentValidator?,
    ): DocumentReply = withContext(io) { client.fetchDocument(url, MAX_DOCUMENT_BYTES, validator) }
}
