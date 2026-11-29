// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.store

import android.content.Context
import com.tinkernorth.trivia.architecture.testing.appModuleDir
import com.tinkernorth.trivia.core.slideshow.SessionSnapshot
import com.tinkernorth.trivia.core.slideshow.SessionStatus
import com.tinkernorth.trivia.core.slideshow.encodeSessionSnapshot
import com.tinkernorth.trivia.di.AppModule
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SessionStoreTest {
    private val json = AppModule.provideJson()

    @Test
    fun `nothing stored reads as no session`() {
        val (context, _) = mapBackedPrefs()

        assertNull(SessionStore(context, json).state.value)
    }

    @Test
    fun `a written snapshot is published and read back after a restart`() {
        val (context, _) = mapBackedPrefs()
        val store = SessionStore(context, json)

        store.write(PAUSED)

        assertEquals(PAUSED, store.state.value)
        assertEquals(PAUSED, SessionStore(context, json).state.value)
    }

    @Test
    fun `the snapshot is kept as json under one key of its own file`() {
        val (context, backing) = mapBackedPrefs()

        SessionStore(context, json).write(PAUSED)

        assertEquals(mapOf(SessionStore.KEY_SNAPSHOT to encodeSessionSnapshot(PAUSED, json)), backing.toMap())
        verifyOnlyPrefsFile(context, SESSION_STORE_FILE)
    }

    @Test
    fun `a newer snapshot replaces the older one`() {
        val (context, _) = mapBackedPrefs()
        val store = SessionStore(context, json)
        store.write(PAUSED)

        store.write(PAUSED.copy(slideIndex = 5, status = SessionStatus.Playing))

        assertEquals(5, SessionStore(context, json).state.value?.slideIndex)
    }

    @Test
    fun `clearing forgets the session`() {
        val (context, backing) = mapBackedPrefs()
        val store = SessionStore(context, json)
        store.write(PAUSED)

        store.clear()

        assertNull(store.state.value)
        assertFalse(backing.containsKey(SessionStore.KEY_SNAPSHOT))
        assertNull(SessionStore(context, json).state.value)
    }

    @Test
    fun `a damaged snapshot reads as no session and is deleted`() {
        val (context, backing) = mapBackedPrefs(mutableMapOf(SessionStore.KEY_SNAPSHOT to """{"sessionId": "abc", "slideIn"""))

        assertNull(SessionStore(context, json).state.value)
        assertFalse(backing.containsKey(SessionStore.KEY_SNAPSHOT))
    }

    @Test
    fun `a value of another type reads as no session and is deleted`() {
        val (context, backing) = mapBackedPrefs(mutableMapOf(SessionStore.KEY_SNAPSHOT to 42))

        assertNull(SessionStore(context, json).state.value)
        assertFalse(backing.containsKey(SessionStore.KEY_SNAPSHOT))
    }

    @Test
    fun `a snapshot whose id could name a path reads as no session`() {
        val unsafe = encodeSessionSnapshot(PAUSED.copy(sessionId = "../catalog_cache"), json)
        val (context, backing) = mapBackedPrefs(mutableMapOf(SessionStore.KEY_SNAPSHOT to unsafe))

        assertNull(SessionStore(context, json).state.value)
        assertFalse(backing.containsKey(SessionStore.KEY_SNAPSHOT))
    }

    @Test
    fun `flushing commits to the disk and says whether it worked`() {
        val (context, _) = mapBackedPrefs()
        val store = SessionStore(context, json)
        val editor = context.getSharedPreferences(SESSION_STORE_FILE, Context.MODE_PRIVATE).edit()

        assertTrue(store.flush())
        verify { editor.commit() }
    }

    @Test
    fun `both backup formats select only the host preferences`() {
        val xml = File(appModuleDir(), "src/main/res/xml")
        val inclusion = """<include domain="sharedpref" path="user_preferences.xml" />"""
        val extraction = File(xml, "data_extraction_rules.xml").readText()

        for (section in listOf("cloud-backup", "device-transfer")) {
            val body = extraction.substringAfter("<$section>").substringBefore("</$section>")
            assertEquals(section, inclusion, body.trim())
        }
        val legacy = File(xml, "backup_rules.xml").readText()
        assertEquals(inclusion, legacy.substringAfter("<full-backup-content>").substringBefore("</full-backup-content>").trim())
    }

    private companion object {
        // Spelled out rather than read from the store: the backup rules name the file this way.
        const val SESSION_STORE_FILE = "session_store"

        val PAUSED =
            SessionSnapshot(
                sessionId = "4b0c6a62-1d0e-4f3a-9c55-7a1e2d3f4b5c",
                packId = "sample-movie-night",
                packTitle = "Sample: movie night",
                packVersionHash = "5f".repeat(32),
                questionCount = 11,
                slideIndex = 3,
                slideElapsedMs = 12_500,
                status = SessionStatus.Paused,
                questionSeconds = 30,
                answerSeconds = 30,
                createdAtMs = 1_760_000_000_000,
                themeChoice = "pack",
            )
    }
}
