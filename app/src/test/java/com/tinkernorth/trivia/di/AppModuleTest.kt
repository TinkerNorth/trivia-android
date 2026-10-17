// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.di

import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppModuleTest {
    @Serializable
    private data class Sample(
        val name: String = DEFAULT_NAME,
        val count: Int = DEFAULT_COUNT,
    )

    @Test
    fun `the json reader skips keys it does not know`() {
        val sample = AppModule.provideJson().decodeFromString<Sample>("""{"name":"$OTHER_NAME","extra":true}""")
        assertEquals(Sample(name = OTHER_NAME), sample)
    }

    @Test
    fun `the json reader takes the default for a null in a field that cannot be null`() {
        val sample = AppModule.provideJson().decodeFromString<Sample>("""{"count":null}""")
        assertEquals(Sample(), sample)
    }

    @Test
    fun `the json writer keeps fields that hold their default`() {
        val text = AppModule.provideJson().encodeToString(Sample())
        assertEquals("""{"name":"$DEFAULT_NAME","count":$DEFAULT_COUNT}""", text)
    }

    @Test
    fun `the segmentation dispatcher runs every task on one thread`() {
        val dispatcher = AppModule.provideSegmentationDispatcher() as ExecutorCoroutineDispatcher
        dispatcher.use {
            val threads = runBlocking { List(TASKS) { async(dispatcher) { Thread.currentThread() } }.awaitAll() }
            val distinctThreads = threads.toSet()
            assertEquals(1, distinctThreads.size)
        }
    }

    @Test
    fun `a failing child leaves the application scope and its siblings running`() {
        val scope = AppModule.provideApplicationScope()
        val failing = scope.launch { error("a composer failed") }
        runBlocking { failing.join() }
        val sibling = scope.async { SIBLING_RESULT }
        val siblingResult = runBlocking { sibling.await() }
        assertEquals(SIBLING_RESULT, siblingResult)
        assertTrue(scope.isActive)
        scope.cancel()
    }

    private companion object {
        const val DEFAULT_NAME = "Movie night"
        const val OTHER_NAME = "Space"
        const val DEFAULT_COUNT = 3
        const val TASKS = 8
        const val SIBLING_RESULT = 42
    }
}
