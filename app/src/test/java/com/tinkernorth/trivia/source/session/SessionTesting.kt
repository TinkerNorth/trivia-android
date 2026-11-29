// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.session

import android.content.Context
import com.tinkernorth.trivia.core.content.APP_JSON
import com.tinkernorth.trivia.core.content.audioTrackDocumentOf
import com.tinkernorth.trivia.core.content.parsePack
import com.tinkernorth.trivia.core.content.themeDocumentOf
import com.tinkernorth.trivia.core.model.AudioTrack
import com.tinkernorth.trivia.core.model.Catalog
import com.tinkernorth.trivia.core.model.PackEntry
import com.tinkernorth.trivia.core.model.Parsed
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import com.tinkernorth.trivia.core.session.ASSETS_FILE
import com.tinkernorth.trivia.core.session.LoadedSession
import com.tinkernorth.trivia.core.session.PACK_FILE
import com.tinkernorth.trivia.core.session.SessionAssets
import com.tinkernorth.trivia.core.session.encodeSessionAssets
import com.tinkernorth.trivia.core.session.sha256Hex
import com.tinkernorth.trivia.core.slideshow.SessionMetadata
import com.tinkernorth.trivia.core.slideshow.questionDurationsOf
import com.tinkernorth.trivia.core.slideshow.timelineFor
import com.tinkernorth.trivia.source.music.MusicGateway
import kotlinx.coroutines.CancellationException
import java.io.File

// An arbitrary moment on the monotonic clock, far from zero.
internal const val T0 = 1_000_000L

internal const val NIGHT_URL = "https://example.com/v1/packs/night.json"
internal const val FISH_URL = "https://example.com/v1/pictures/fish.png"
internal const val CHIME_URL = "https://example.com/v1/audio/chime.ogg"
internal const val ROCKET_URL = "https://example.com/v1/pictures/rocket.png"
internal const val FISH_FILE = "fish-file.png"
internal const val ROCKET_FILE = "rocket-file.png"
internal const val CHIME_FILE = "chime-file.ogg"

internal val NIGHT_ENTRY = PackEntry(id = "night", title = "Movie night", url = NIGHT_URL)
internal val NIGHT_CATALOG = Catalog(listOf(NIGHT_ENTRY), emptyMap(), emptyMap(), null, null)
internal val CHIME = AudioTrack(id = "chime", url = CHIME_URL, title = "Chime", attribution = "Chime, CC0", gainDb = -6f)

// Three questions whose slides all differ in length: 10 and 5 s, 20 and 10 s, then the pack's 30 and 15 s.
internal const val NIGHT_PACK =
    """{"schemaVersion": 1, "id": "night", "title": "Movie night", "questionSeconds": 30, "answerSeconds": 15,""" +
        """ "questions": [""" +
        """{"id": "q1", "type": "true_false", "statement": "Nemo is a clownfish.", "answer": true,""" +
        """ "questionSeconds": 10, "answerSeconds": 5, "image": "../pictures/fish.png"},""" +
        """{"id": "q2", "type": "true_false", "statement": "Up has kites.", "answer": false,""" +
        """ "questionSeconds": 20, "answerSeconds": 10, "image": "../pictures/rocket.png"},""" +
        """{"id": "q3", "type": "true_false", "statement": "Simba is a lion.", "answer": true}]}"""

internal val NIGHT_SLIDE_MS = listOf(10_000L, 5_000L, 20_000L, 10_000L, 30_000L, 15_000L)

/**
 * Stands in for PreparationCoordinator: by default each preparation writes the night pack into a new
 * session folder, as preparation would, and hands it over at once.
 */
internal class FakePreparations(
    private val files: SessionFilesGateway,
) {
    val requests = mutableListOf<PreparationRequest>()
    var cancelled = 0
    private var made = 0

    var behaviour: suspend (PreparationRequest) -> PreparationResult = { prepareNight(it) }

    suspend fun prepare(request: PreparationRequest): PreparationResult {
        requests += request
        try {
            return behaviour(request)
        } catch (e: CancellationException) {
            cancelled += 1
            throw e
        }
    }

    fun prepareNight(request: PreparationRequest): PreparationResult.Prepared {
        val id = "session-${++made}"
        val bytes = NIGHT_PACK.toByteArray()
        files.create(id)
        files.write(id, PACK_FILE, bytes)
        File(files.folderOf(id), FISH_FILE).writeBytes(byteArrayOf(1))
        File(files.folderOf(id), ROCKET_FILE).writeBytes(byteArrayOf(3))
        File(files.folderOf(id), CHIME_FILE).writeBytes(byteArrayOf(2))
        val assets =
            SessionAssets(
                packUrl = NIGHT_URL,
                theme = themeDocumentOf(TINKERNORTH_SLIDE_THEME),
                music = audioTrackDocumentOf(CHIME),
                files = mapOf(FISH_URL to FISH_FILE, ROCKET_URL to ROCKET_FILE, CHIME_URL to CHIME_FILE),
            )
        files.write(id, ASSETS_FILE, encodeSessionAssets(assets, APP_JSON))
        val pack = (parsePack(bytes, NIGHT_URL, APP_JSON, allowCleartext = true) as Parsed.Ok).model
        val metadata = SessionMetadata(id, "night", "Movie night", sha256Hex(bytes), CREATED_AT_MS, request.themeChoice.storageValue)
        val session = LoadedSession(metadata, pack, TINKERNORTH_SLIDE_THEME, CHIME, assets, files.folderOf(id))
        return PreparationResult.Prepared(PreparedSession(session, timelineFor(questionDurationsOf(pack), request.secondsPerSlide)))
    }

    private companion object {
        const val CREATED_AT_MS = 1_760_000_000_000L
    }
}

/** Keeps what the coordinator asks of the music, and can take the audio away like another app. */
internal class FakeMusic : MusicGateway {
    val calls = mutableListOf<String>()
    var currentTrack: File? = null
        private set
    var currentVolume = -1f
        private set
    private var trackFailure: ((File) -> Unit)? = null
    private var focusLoss: (() -> Unit)? = null

    override fun setTrack(file: File?) {
        currentTrack = file
    }

    override fun setVolume(volume: Float) {
        currentVolume = volume
    }

    override fun play() {
        calls += "play"
    }

    override fun pause() {
        calls += "pause"
    }

    override fun restart() {
        calls += "restart"
    }

    override fun stop() {
        calls += "stop"
    }

    override fun setFocusLossListener(listener: (() -> Unit)?) {
        focusLoss = listener
    }

    override fun setTrackFailureListener(listener: (File) -> Unit) {
        trackFailure = listener
    }

    fun failTrack(file: File) {
        trackFailure?.invoke(file)
    }

    override fun attach(context: Context) = Unit

    override fun detach() = Unit

    fun loseFocus() {
        focusLoss?.invoke()
    }
}
