// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MusicStateTest {
    private val carryingOn = MusicState(track = TRACK, playing = true, positionMs = 42_000)

    @Test
    fun `nothing plays until asked, at the medium level, from the bundled track`() {
        val fresh = MusicState()

        assertFalse(fresh.audible)
        assertEquals(null, fresh.track)
        assertEquals(0.6f, fresh.volume, 0f)
    }

    @Test
    fun `pausing and playing keep the place`() {
        val paused = carryingOn.paused()

        assertFalse(paused.playing)
        assertEquals(carryingOn.fromTheTop, paused.fromTheTop)
        assertEquals(carryingOn, paused.playing())
    }

    @Test
    fun `a restart plays from the top`() {
        val restarted = carryingOn.paused().restarted()

        assertTrue(restarted.playing)
        assertEquals(0, restarted.positionMs)
        assertNotEquals(carryingOn.fromTheTop, restarted.fromTheTop)
    }

    @Test
    fun `stopping goes back to the top without playing`() {
        val stopped = carryingOn.stopped()

        assertFalse(stopped.playing)
        assertEquals(0, stopped.positionMs)
        assertNotEquals(carryingOn.fromTheTop, stopped.fromTheTop)
    }

    @Test
    fun `another track starts from its top, the same one carries on`() {
        val other = carryingOn.withTrack(File("/sessions/b/other.ogg"))

        assertEquals(0, other.positionMs)
        assertNotEquals(carryingOn.fromTheTop, other.fromTheTop)
        assertSame(carryingOn, carryingOn.withTrack(TRACK))
        assertNotEquals(carryingOn.fromTheTop, carryingOn.withTrack(null).fromTheTop)
    }

    @Test
    fun `turned all the way down, playing music makes no sound`() {
        assertFalse(carryingOn.withVolume(0f).audible)
        assertTrue(carryingOn.withVolume(0.35f).audible)
    }

    @Test
    fun `the volume stays between 0 and 1`() {
        assertEquals(1f, carryingOn.withVolume(1.4f).volume, 0f)
        assertEquals(0f, carryingOn.withVolume(-0.2f).volume, 0f)
    }

    @Test
    fun `a released player's place is kept for the next one`() {
        assertEquals(61_500, carryingOn.releasedAt(61_500).positionMs)
        assertEquals(0, carryingOn.releasedAt(-1).positionMs)
    }

    private companion object {
        val TRACK = File("/sessions/a/track.ogg")
    }
}
