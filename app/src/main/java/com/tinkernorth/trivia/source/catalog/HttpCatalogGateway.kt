// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.catalog

import android.content.Context
import android.util.Log
import com.tinkernorth.trivia.BuildConfig
import com.tinkernorth.trivia.core.content.parseCatalog
import com.tinkernorth.trivia.core.model.AppVersion
import com.tinkernorth.trivia.core.model.Catalog
import com.tinkernorth.trivia.core.model.Parsed
import com.tinkernorth.trivia.core.model.appVersionOf
import com.tinkernorth.trivia.core.net.DocumentGateway
import com.tinkernorth.trivia.core.net.DocumentReply
import com.tinkernorth.trivia.core.net.DocumentValidator
import com.tinkernorth.trivia.core.net.isEchoableEtag
import com.tinkernorth.trivia.di.AllowCleartext
import com.tinkernorth.trivia.di.IoDispatcher
import com.tinkernorth.trivia.source.system.hasLocalNetworkPermission
import com.tinkernorth.trivia.source.system.needsLocalNetworkPermission
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Catalogs over HTTP, with the last good copy of each server's saved in the app's no-backup files: a
 * copy of something the server can always send again has no place in a backup, and unlike the cache
 * folder, the system never clears it to free space, so the copy is there when the server is not.
 * A saved copy is revalidated with its ETag (a 304 serves it), and stands in, marked stale, whenever
 * the server fails or sends something the app cannot read. A server elsewhere on the local network is
 * asked nothing until the app holds the local network permission where Android enforces it.
 */
@Singleton
class HttpCatalogGateway internal constructor(
    private val documents: DocumentGateway,
    private val cache: CatalogCache,
    private val json: Json,
    private val appVersion: AppVersion,
    private val allowCleartext: Boolean,
    private val io: CoroutineDispatcher,
    private val localNetworkAllowed: () -> Boolean,
) : CatalogGateway {
    @Inject
    constructor(
        documents: DocumentGateway,
        json: Json,
        @ApplicationContext context: Context,
        @AllowCleartext allowCleartext: Boolean,
        @IoDispatcher io: CoroutineDispatcher,
    ) : this(
        documents = documents,
        cache = CatalogCache { File(context.noBackupFilesDir, CATALOG_CACHE_DIRECTORY) },
        json = json,
        appVersion = appVersionOf(BuildConfig.VERSION_NAME),
        allowCleartext = allowCleartext,
        io = io,
        localNetworkAllowed = { hasLocalNetworkPermission(context) },
    )

    override suspend fun savedCatalog(catalogUrl: String): Catalog? =
        withContext(io) {
            (cache.read(catalogUrl)?.let(::read) as? Parsed.Ok)?.model?.copy(sourceUrl = catalogUrl, fromDisk = true)
        }

    override suspend fun fetchCatalog(catalogUrl: String): CatalogFetch =
        withContext(io) {
            val cached = cache.read(catalogUrl)
            val fetch =
                if (needsLocalNetworkPermission(catalogUrl) && !localNetworkAllowed()) {
                    fallBack(cached, CatalogProblem.LocalNetworkPermissionNeeded)
                } else {
                    val validator = cached?.etag?.let { DocumentValidator(cached.finalUrl, it) }
                    outcomeOf(catalogUrl, documents.fetch(catalogUrl, validator), cached)
                }
            Log.i(TAG, "catalog: ${fetch.summary()}")
            when (fetch) {
                is CatalogFetch.Fresh -> fetch.copy(catalog = fetch.catalog.copy(sourceUrl = catalogUrl))
                is CatalogFetch.Stale -> fetch.copy(catalog = fetch.catalog.copy(sourceUrl = catalogUrl, fromDisk = true))
                is CatalogFetch.Failed -> fetch
            }
        }

    private suspend fun outcomeOf(
        catalogUrl: String,
        reply: DocumentReply,
        cached: CachedCatalog?,
    ): CatalogFetch {
        val failure = reply.failure
        return when {
            reply.notModified && cached != null -> revalidated(catalogUrl, cached, reply)
            failure != null -> fallBack(cached, problemOf(failure))
            else -> received(catalogUrl, reply, cached)
        }
    }

    // A 304: the saved copy is current. It is read against the URL the confirmation came from, and
    // saved again only when that URL or the ETag changed.
    private suspend fun revalidated(
        catalogUrl: String,
        cached: CachedCatalog,
        reply: DocumentReply,
    ): CatalogFetch {
        val current = CachedCatalog(cached.bytes, reply.etag?.takeIf(::isEchoableEtag) ?: cached.etag, reply.finalUrl)
        return when (val parsed = read(current)) {
            is Parsed.Ok -> {
                if (current.etag != cached.etag || current.finalUrl != cached.finalUrl) cache.write(catalogUrl, current)
                CatalogFetch.Fresh(parsed.model)
            }
            // A saved copy that no longer reads is dropped, and the catalog fetched in full.
            is Parsed.Rejected -> {
                cache.forget(catalogUrl)
                outcomeOf(catalogUrl, documents.fetch(catalogUrl), cached = null)
            }
        }
    }

    // A 200: a catalog the app can read is saved as the new last good copy; one it cannot read leaves
    // the saved copy as it was.
    private fun received(
        catalogUrl: String,
        reply: DocumentReply,
        cached: CachedCatalog?,
    ): CatalogFetch {
        val arrived = CachedCatalog(reply.bytes ?: ByteArray(0), reply.etag?.takeIf(::isEchoableEtag), reply.finalUrl)
        return when (val parsed = read(arrived)) {
            is Parsed.Ok -> {
                cache.write(catalogUrl, arrived)
                CatalogFetch.Fresh(parsed.model)
            }
            is Parsed.Rejected -> fallBack(cached, problemOf(parsed))
        }
    }

    // Stale on error: the last good copy stands in for a server that failed, marked with why.
    private fun fallBack(
        cached: CachedCatalog?,
        problem: CatalogProblem,
    ): CatalogFetch {
        val saved = cached?.let(::read) as? Parsed.Ok<Catalog>
        return if (saved != null) CatalogFetch.Stale(saved.model, problem) else CatalogFetch.Failed(problem)
    }

    private fun read(catalog: CachedCatalog): Parsed<Catalog> =
        parseCatalog(catalog.bytes, catalog.finalUrl, appVersion, json, allowCleartext)
}

private fun CatalogFetch.summary(): String =
    when (this) {
        is CatalogFetch.Fresh -> "fresh, ${catalog.packs.size} packs"
        is CatalogFetch.Stale -> "last good copy, ${catalog.packs.size} packs ($problem)"
        is CatalogFetch.Failed -> "failed ($problem)"
    }

private const val TAG = "HttpCatalogGateway"

// In the app's no-backup files folder.
private const val CATALOG_CACHE_DIRECTORY = "catalog_cache"
