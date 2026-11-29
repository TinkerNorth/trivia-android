// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.session

import android.content.Context
import android.util.Log
import com.tinkernorth.trivia.core.content.audioTrackDocumentOf
import com.tinkernorth.trivia.core.content.parsePack
import com.tinkernorth.trivia.core.content.themeDocumentOf
import com.tinkernorth.trivia.core.media.ImageHeader
import com.tinkernorth.trivia.core.media.SNIFF_BYTES
import com.tinkernorth.trivia.core.media.isWithinPixelLimits
import com.tinkernorth.trivia.core.media.sniffAudio
import com.tinkernorth.trivia.core.media.sniffFont
import com.tinkernorth.trivia.core.media.sniffImage
import com.tinkernorth.trivia.core.model.AudioTrack
import com.tinkernorth.trivia.core.model.Pack
import com.tinkernorth.trivia.core.model.PackEntry
import com.tinkernorth.trivia.core.model.ParseReport
import com.tinkernorth.trivia.core.model.Parsed
import com.tinkernorth.trivia.core.model.PortraitMode
import com.tinkernorth.trivia.core.model.PortraitSources
import com.tinkernorth.trivia.core.model.Question
import com.tinkernorth.trivia.core.model.SlideTheme
import com.tinkernorth.trivia.core.net.BYTES_PER_MB
import com.tinkernorth.trivia.core.net.DocumentGateway
import com.tinkernorth.trivia.core.net.FREE_SPACE_MARGIN_BYTES
import com.tinkernorth.trivia.core.net.MAX_PACK_DOWNLOAD_BYTES
import com.tinkernorth.trivia.core.net.TriviaHttpClient
import com.tinkernorth.trivia.core.portrait.PictureFacts
import com.tinkernorth.trivia.core.portrait.PortraitAvailability
import com.tinkernorth.trivia.core.portrait.PortraitPlan
import com.tinkernorth.trivia.core.portrait.portraitPlanFor
import com.tinkernorth.trivia.core.session.ASSETS_FILE
import com.tinkernorth.trivia.core.session.DownloadBudget
import com.tinkernorth.trivia.core.session.LoadedSession
import com.tinkernorth.trivia.core.session.MediaFile
import com.tinkernorth.trivia.core.session.MediaKind
import com.tinkernorth.trivia.core.session.MediaOutcome
import com.tinkernorth.trivia.core.session.PACK_FILE
import com.tinkernorth.trivia.core.session.SessionAssets
import com.tinkernorth.trivia.core.session.StoredPortrait
import com.tinkernorth.trivia.core.session.degradeReportOf
import com.tinkernorth.trivia.core.session.emojiWithoutPictures
import com.tinkernorth.trivia.core.session.encodeSessionAssets
import com.tinkernorth.trivia.core.session.mediaOf
import com.tinkernorth.trivia.core.session.packMusicFor
import com.tinkernorth.trivia.core.session.packThemeFor
import com.tinkernorth.trivia.core.session.preparationEstimateBytes
import com.tinkernorth.trivia.core.session.sha256Hex
import com.tinkernorth.trivia.core.slideshow.SessionMetadata
import com.tinkernorth.trivia.core.slideshow.questionDurationsOf
import com.tinkernorth.trivia.core.slideshow.timelineFor
import com.tinkernorth.trivia.di.AllowCleartext
import com.tinkernorth.trivia.di.IoDispatcher
import com.tinkernorth.trivia.source.media.canPlayMedia
import com.tinkernorth.trivia.source.portrait.PortraitFolder
import com.tinkernorth.trivia.source.portrait.PortraitMaker
import com.tinkernorth.trivia.source.system.hasLocalNetworkPermission
import com.tinkernorth.trivia.source.system.needsLocalNetworkPermission
import com.tinkernorth.trivia.source.theme.readBundledTheme
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What preparation needs from the device besides the network and the disk, passed as one: whether plain
 * HTTP and the local network may be reached, the app's own themes, and how a new session is named and
 * dated (the date is for display only).
 */
internal class PreparationEnvironment(
    val allowCleartext: Boolean,
    val localNetworkAllowed: () -> Boolean,
    val builtInTheme: (String) -> SlideTheme?,
    val canPlay: (File, MediaKind) -> Boolean,
    val newSessionId: () -> String = { UUID.randomUUID().toString() },
    val wallClockMs: () -> Long = System::currentTimeMillis,
)

/**
 * Prepares a pack for offline play (docs/api.md has the rules): fetches and reads the pack, chooses its
 * theme and music, makes sure the device has room, downloads every file it uses three at a time into a
 * new session folder, keeps those whose first bytes are what their use needs, makes each mystery star's
 * portrait (PortraitMaker: its silhouette's mask, or a cut-out on the device), checks whether emoji shown
 * as text can be drawn, and writes assets.json. A file that fails only degrades its slide; the pack
 * itself failing is the only hard error. Cancellable between any two steps: a preparation that is
 * cancelled or fails deletes its own folder and touches no other. Its progress lives here, so a screen
 * made again shows it at once.
 */
@Singleton
class PreparationCoordinator internal constructor(
    private val documents: DocumentGateway,
    private val client: TriviaHttpClient,
    private val files: SessionFilesGateway,
    private val portraits: PortraitMaker,
    private val glyphs: GlyphChecker,
    private val json: Json,
    private val io: CoroutineDispatcher,
    private val environment: PreparationEnvironment,
) {
    @Inject
    constructor(
        documents: DocumentGateway,
        client: TriviaHttpClient,
        files: SessionFilesGateway,
        portraits: PortraitMaker,
        glyphs: GlyphChecker,
        json: Json,
        @ApplicationContext context: Context,
        @IoDispatcher io: CoroutineDispatcher,
        @AllowCleartext allowCleartext: Boolean,
    ) : this(
        documents = documents,
        client = client,
        files = files,
        portraits = portraits,
        glyphs = glyphs,
        json = json,
        io = io,
        environment =
            PreparationEnvironment(
                canPlay = ::canPlayMedia,
                allowCleartext = allowCleartext,
                localNetworkAllowed = { hasLocalNetworkPermission(context) },
                builtInTheme = { id -> readBundledTheme(id, json, context.resources::openRawResource) },
            ),
    )

    private val lifetime = Mutex()
    private val progressState = MutableStateFlow(PreparationProgress())
    val progress: StateFlow<PreparationProgress> = progressState.asStateFlow()

    /** Prepares [request]'s pack into a new session folder, or says why the pack cannot be played. */
    suspend fun prepare(request: PreparationRequest): PreparationResult = lifetime.withLock { prepareExclusively(request) }

    private suspend fun prepareExclusively(request: PreparationRequest): PreparationResult =
        handOverPreparedFolder(io, files::delete) {
            progressState.value = PreparationProgress(PreparationStage.FetchingPack)
            var prepared = false
            try {
                val result =
                    when (val fetched = fetchPack(request.entry)) {
                        is PackFetch.Failed -> PreparationResult.Failed(fetched.failure)
                        is PackFetch.Fetched -> prepareFetched(request, fetched)
                    }
                prepared = result is PreparationResult.Prepared
                Log.i(TAG, "preparation: ${result.summary()}")
                result
            } finally {
                // A preparation that did not get as far as a session, cancelled ones included, leaves
                // nothing to show.
                if (!prepared) progressState.value = PreparationProgress()
            }
        }

    private suspend fun fetchPack(entry: PackEntry): PackFetch {
        if (needsLocalNetworkPermission(entry.url) && !environment.localNetworkAllowed()) {
            return PackFetch.Failed(PreparationFailure.LocalNetworkPermissionNeeded)
        }
        val reply = documents.fetch(entry.url)
        val failure = reply.failure
        val bytes = reply.bytes
        return when {
            failure != null -> PackFetch.Failed(failureOf(failure))
            bytes == null -> PackFetch.Failed(PreparationFailure.UnexpectedResponse)
            else ->
                when (val parsed = parsePack(bytes, reply.finalUrl, json, environment.allowCleartext)) {
                    is Parsed.Rejected -> PackFetch.Failed(failureOf(parsed))
                    is Parsed.Ok -> PackFetch.Fetched(bytes, reply.finalUrl, parsed.model, parsed.report)
                }
        }
    }

    private suspend fun prepareFetched(
        request: PreparationRequest,
        fetched: PackFetch.Fetched,
    ): PreparationResult {
        val packTheme = packThemeFor(fetched.pack, request.entry, request.catalog, environment.builtInTheme)
        val music = packMusicFor(fetched.pack, request.entry, request.catalog)
        val media = mediaOf(fetched.pack, packTheme, music)
        val estimate = preparationEstimateBytes(fetched.bytes.size.toLong(), media)
        if (!files.hasRoomFor(estimate)) {
            return PreparationResult.Failed(PreparationFailure.NotEnoughSpace(estimate + FREE_SPACE_MARGIN_BYTES))
        }
        val sessionId = environment.newSessionId()
        var handedOver = false
        try {
            files.create(sessionId)
            files.write(sessionId, PACK_FILE, fetched.bytes)
            val session = fill(sessionId, request, fetched, Choices(packTheme, music, media))
            handedOver = true
            return PreparationResult.Prepared(session)
        } catch (e: SpaceNeeded) {
            return PreparationResult.Failed(PreparationFailure.NotEnoughSpace(e.bytes + FREE_SPACE_MARGIN_BYTES))
        } catch (e: IOException) {
            Log.w(TAG, "session files could not be written", e)
            return PreparationResult.Failed(PreparationFailure.StorageFailed)
        } finally {
            portraits.release()
            if (!handedOver) files.delete(sessionId)
        }
    }

    private suspend fun fill(
        sessionId: String,
        request: PreparationRequest,
        fetched: PackFetch.Fetched,
        choices: Choices,
    ): PreparedSession {
        val budget = DownloadBudget(MAX_PACK_DOWNLOAD_BYTES - fetched.bytes.size)
        val outcomes = downloadAll(sessionId, choices.media, budget)
        val kept = outcomes.mapNotNull { (url, outcome) -> (outcome as? MediaOutcome.Kept)?.let { url to it.fileName } }.toMap()
        val made = portraitsOf(sessionId, fetched.pack, outcomes, kept)
        progressState.value = PreparationProgress(PreparationStage.Finishing)
        val textEmoji = emojiWithoutPictures(fetched.pack, kept.filterValues(MediaKind.Image::accepts).keys)
        val glyphless = textEmoji.filterNot { glyphs.canDraw(it.emoji) }.map(Question::id)
        val report = degradeReportOf(fetched.report, choices.media, outcomes, glyphless.size, made.notCutOut)
        // A track that did not arrive is not the session's: the bundled one plays, with its own credit.
        val music = choices.music?.takeUnless { report.musicFailed }
        val assets =
            SessionAssets(
                packUrl = fetched.finalUrl,
                theme = themeDocumentOf(choices.packTheme),
                music = music?.let(::audioTrackDocumentOf),
                files = kept,
                portraits = made.portraits,
                emojiWithoutGlyphs = glyphless,
                report = report,
            )
        val encoded = encodeSessionAssets(assets, json)
        requireSpace(encoded.size.toLong())
        files.write(sessionId, ASSETS_FILE, encoded)
        progressState.value = PreparationProgress(PreparationStage.Done, summary = report)
        val session =
            LoadedSession(
                metadata = metadataOf(sessionId, request, fetched),
                pack = fetched.pack,
                packTheme = choices.packTheme,
                music = music,
                assets = assets,
                folder = files.folderOf(sessionId),
            )
        return PreparedSession(session, timelineFor(questionDurationsOf(fetched.pack), request.secondsPerSlide))
    }

    private fun metadataOf(
        sessionId: String,
        request: PreparationRequest,
        fetched: PackFetch.Fetched,
    ): SessionMetadata =
        SessionMetadata(
            sessionId = sessionId,
            // The entry's id is the pack's for good; the title is the pack's own, else the entry's.
            packId = request.entry.id,
            packTitle = fetched.pack.title ?: request.entry.title,
            packVersionHash = sha256Hex(fetched.bytes),
            createdAtMs = environment.wallClockMs(),
            themeChoice = request.themeChoice.storageValue,
        )

    private suspend fun downloadAll(
        sessionId: String,
        media: List<MediaFile>,
        budget: DownloadBudget,
    ): Map<String, MediaOutcome> {
        val byUrl = media.groupBy(MediaFile::url)
        progressState.value = PreparationProgress(PreparationStage.Downloading, done = 0, total = byUrl.size)
        val permits = Semaphore(PARALLEL_DOWNLOADS)
        val finished = AtomicInteger()
        return coroutineScope {
            byUrl
                .map { (url, uses) ->
                    async {
                        permits.withPermit {
                            ensureActive()
                            val outcome = fetchMedia(sessionId, uses, budget)
                            val count = finished.incrementAndGet()
                            progressState.update { it.copy(done = maxOf(it.done, count)) }
                            url to outcome
                        }
                    }
                }.awaitAll()
                .toMap()
        }
    }

    // The download is capped at what is left of the pack's 250 MB, and interrupted when the
    // preparation is cancelled; the platform then ends the request and the client deletes the
    // partial file.
    private suspend fun fetchMedia(
        sessionId: String,
        uses: List<MediaFile>,
        budget: DownloadBudget,
    ): MediaOutcome {
        val url = uses.first().url
        val cap = budget.reserve(uses.maxOf { it.kind.maxBytes })
        if (cap == 0L) {
            Log.w(TAG, "Media left out: the pack's 250 MB are used up")
            return MediaOutcome.Missing
        }
        var written = 0L
        try {
            val target = files.downloadTarget(sessionId, url)
            val reply = runInterruptible { client.download(url, target, cap) }
            if (reply.failure != null) return MediaOutcome.Missing
            val outcome = keep(sessionId, uses, target)
            if (outcome is MediaOutcome.Kept) written = reply.bytesWritten
            return outcome
        } finally {
            budget.settle(cap, written)
        }
    }

    private fun keep(
        sessionId: String,
        uses: List<MediaFile>,
        target: File,
    ): MediaOutcome {
        val url = uses.first().url
        val length = target.length()
        val head = readHead(target, SNIFF_BYTES)
        val recognised =
            head?.let { header ->
                uses.firstNotNullOfOrNull { use ->
                    recognise(use.kind, header)?.takeIf {
                        length <= use.kind.maxBytes && environment.canPlay(target, use.kind)
                    }
                }
            }
        if (recognised == null) {
            Log.w(TAG, "Unrecognised media file")
            files.discardDownload(sessionId, url)
            return MediaOutcome.Missing
        }
        return try {
            MediaOutcome.Kept(files.keepDownload(sessionId, url, recognised.extension), recognised.image)
        } catch (_: IOException) {
            Log.w(TAG, "Media could not be kept")
            files.discardDownload(sessionId, url)
            MediaOutcome.Missing
        }
    }

    // Every portrait follows the contract's order with the pictures that arrived. The step counts the
    // portraits that need a mask or a cut-out; a placeholder needs neither.
    private suspend fun portraitsOf(
        sessionId: String,
        pack: Pack,
        outcomes: Map<String, MediaOutcome>,
        kept: Map<String, String>,
    ): MadePortraits {
        val stars = pack.questions.filterIsInstance<Question.MysteryStar>().map { star -> star to availabilityOf(star, outcomes) }
        val toMake = stars.filter { (star, arrived) -> portraitPlanFor(star.portrait, arrived) !is PortraitPlan.Placeholder }
        if (toMake.isNotEmpty()) progressState.value = PreparationProgress(PreparationStage.CuttingOut, done = 0, total = toMake.size)
        val folder = PortraitFolder(kept) { name -> files.fileOf(sessionId, name) }
        val counted = toMake.map { (star, _) -> star.id }.toSet()
        var done = 0
        val bySource = mutableMapOf<PortraitSources, StoredPortrait>()
        val made =
            stars.associate { (star, arrived) ->
                val key = star.portrait.copy(credit = null)
                val portrait =
                    bySource.getOrPut(key) {
                        if (star.id in counted) requireSpace(MAX_PORTRAIT_OUTPUT_BYTES)
                        portraits.portraitOf(star, arrived, folder)
                    }
                if (star.id in counted) {
                    done += 1
                    progressState.update { it.copy(done = done) }
                }
                star.id to portrait
            }
        // An original that arrived puts cutting it out on the device ahead of the placeholder, so a star
        // left on the placeholder with its original is one the device could not cut out.
        val notCutOut = stars.count { (star, arrived) -> arrived.original != null && made[star.id]?.mode == PortraitMode.Placeholder }
        return MadePortraits(made, notCutOut)
    }

    private fun requireSpace(bytes: Long) {
        if (!files.hasRoomFor(bytes)) throw SpaceNeeded(bytes)
    }

    private class SpaceNeeded(
        val bytes: Long,
    ) : IOException()

    // Each mystery star's portrait by question id, and how many of them the device could not cut out.
    private class MadePortraits(
        val portraits: Map<String, StoredPortrait>,
        val notCutOut: Int,
    )

    // The theme, music and files preparation chose for a pack, before any of them is fetched.
    private class Choices(
        val packTheme: SlideTheme,
        val music: AudioTrack?,
        val media: List<MediaFile>,
    )

    private sealed interface PackFetch {
        class Fetched(
            val bytes: ByteArray,
            val finalUrl: String,
            val pack: Pack,
            val report: ParseReport,
        ) : PackFetch

        class Failed(
            val failure: PreparationFailure,
        ) : PackFetch
    }
}

// What a download's first bytes say it is, when that is what its use needs.
private class Recognised(
    val extension: String,
    val image: ImageHeader? = null,
)

private fun recognise(
    kind: MediaKind,
    head: ByteArray,
): Recognised? =
    when (kind) {
        MediaKind.Image ->
            sniffImage(head)
                ?.takeIf { isWithinPixelLimits(it.widthPx, it.heightPx) }
                ?.let { Recognised(it.format.extension, it) }
        MediaKind.Font -> sniffFont(head)?.let { Recognised(it.extension) }
        MediaKind.Audio -> sniffAudio(head)?.let { Recognised(it.extension) }
    }

private fun availabilityOf(
    star: Question.MysteryStar,
    outcomes: Map<String, MediaOutcome>,
): PortraitAvailability =
    PortraitAvailability(
        silhouette = factsOf(star.portrait.silhouette, outcomes),
        cutout = factsOf(star.portrait.cutout, outcomes),
        original = factsOf(star.portrait.original, outcomes),
    )

private fun factsOf(
    url: String?,
    outcomes: Map<String, MediaOutcome>,
): PictureFacts? {
    val image = (outcomes[url] as? MediaOutcome.Kept)?.image ?: return null
    return PictureFacts(image.widthPx, image.heightPx, image.hasAlpha)
}

private fun PreparationResult.summary(): String =
    when (this) {
        is PreparationResult.Prepared -> "${session.session.pack.questions.size} questions, ${session.session.assets.report}"
        is PreparationResult.Failed -> "failed ($failure)"
    }

private const val TAG = "PreparationCoordinator"

// Downloads at a time: enough to hide each request's latency, few enough for a TV's network and disk.
private const val PARALLEL_DOWNLOADS = 3

// Two 1024-pixel RGBA squares, including PNG scan lines, headers and deflate overhead.
private const val MAX_PORTRAIT_OUTPUT_BYTES = 10L * BYTES_PER_MB

// withContext can discard an IO result if its caller is cancelled before resuming. Keep the
// folder owned here until the caller actually receives the result.
internal suspend fun handOverPreparedFolder(
    io: CoroutineDispatcher,
    discard: (String) -> Unit,
    prepare: suspend () -> PreparationResult,
): PreparationResult {
    var pending: String? = null
    try {
        return withContext(io) {
            prepare().also {
                pending =
                    (it as? PreparationResult.Prepared)
                        ?.session
                        ?.session
                        ?.metadata
                        ?.sessionId
            }
        }.also { pending = null }
    } finally {
        pending?.let { id -> withContext(NonCancellable + io) { discard(id) } }
    }
}
