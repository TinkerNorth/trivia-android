// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.core.session

import com.tinkernorth.trivia.core.content.APP_JSON
import com.tinkernorth.trivia.core.content.audioTrackDocumentOf
import com.tinkernorth.trivia.core.content.parsePack
import com.tinkernorth.trivia.core.content.themeDocumentOf
import com.tinkernorth.trivia.core.model.Parsed
import com.tinkernorth.trivia.core.model.TINKERNORTH_SLIDE_THEME
import com.tinkernorth.trivia.core.slideshow.SessionSnapshot
import com.tinkernorth.trivia.core.slideshow.SessionStatus
import com.tinkernorth.trivia.core.slideshow.metadataOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class LoadedSessionTest {
    private val folder = File("/sessions/kept")
    private val packBytes = PACK_TEXT.toByteArray()
    private val assets =
        SessionAssets(
            packUrl = PACK_URL,
            theme = themeDocumentOf(TINKERNORTH_SLIDE_THEME),
            music = audioTrackDocumentOf(track("chime")),
            files = mapOf(media("chime.ogg") to "chime-file.ogg"),
        )
    private val snapshot = snapshotOf(sha256Hex(packBytes))

    private fun read(
        pack: ByteArray? = packBytes,
        kept: ByteArray? = encodeSessionAssets(assets, APP_JSON),
        of: SessionSnapshot = snapshot,
    ): LoadedSession? = keptSessionOf(of, pack, kept, folder, APP_JSON, allowCleartext = false)

    @Test
    fun `a whole folder reads back as the session it was prepared as`() {
        val pack = (parsePack(packBytes, PACK_URL, APP_JSON, false) as Parsed.Ok).model

        val expected = LoadedSession(metadataOf(snapshot), pack, TINKERNORTH_SLIDE_THEME, track("chime"), assets, folder)
        assertEquals(expected, read())
    }

    @Test
    fun `a missing pack or missing assets read as nothing`() {
        assertNull(read(pack = null))
        assertNull(read(kept = null))
    }

    @Test
    fun `a pack that is not the one the snapshot fingerprinted reads as nothing`() {
        assertNull(read(pack = PACK_TEXT.replace("clownfish", "goldfish").toByteArray()))
    }

    @Test
    fun `a pack that no longer reads under this build's rules reads as nothing`() {
        val unreadable = """{"schemaVersion": 1, "questions": []}""".toByteArray()

        assertNull(read(pack = unreadable, of = snapshotOf(sha256Hex(unreadable))))
    }

    @Test
    fun `assets in another layout or with a theme that no longer reads read as nothing`() {
        assertNull(read(kept = encodeSessionAssets(assets.copy(formatVersion = 2), APP_JSON)))
        assertNull(read(kept = encodeSessionAssets(assets.copy(theme = assets.theme.copy(id = "Not A Slug")), APP_JSON)))
    }

    @Test
    fun `a session finds its files by url, and its track only when it was kept`() {
        val session = checkNotNull(read())

        assertEquals(File(folder, "chime-file.ogg"), session.fileFor(media("chime.ogg"), MediaKind.Audio))
        assertNull(session.fileFor(media("lost.png")))
        assertNull(session.fileFor(null))
        assertEquals(File(folder, "chime-file.ogg"), session.musicFile)
        assertEquals(File(folder, "mask.png"), session.fileNamed("mask.png"))
        assertNull(session.copy(music = null).musicFile)
    }

    private companion object {
        const val PACK_URL = "${BASE}packs/night.json"
        const val PACK_TEXT =
            """{"schemaVersion": 1, "questions": [""" +
                """{"id": "q1", "type": "true_false", "statement": "Nemo is a clownfish.", "answer": true}]}"""

        fun snapshotOf(hash: String) =
            SessionSnapshot(
                sessionId = "kept",
                packId = "night",
                packTitle = "Movie night",
                packVersionHash = hash,
                questionCount = 1,
                slideIndex = 1,
                slideElapsedMs = 2_000,
                status = SessionStatus.Paused,
                questionSeconds = 30,
                answerSeconds = 30,
                createdAtMs = 1_760_000_000_000,
                themeChoice = "pack",
            )
    }
}
