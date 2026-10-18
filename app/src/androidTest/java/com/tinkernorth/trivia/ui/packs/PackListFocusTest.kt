// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.packs

import android.content.Context
import android.view.KeyEvent
import android.view.View
import androidx.core.content.edit
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.source.store.ServerStore
import com.tinkernorth.trivia.ui.awaitScreen
import com.tinkernorth.trivia.ui.focusWalk
import com.tinkernorth.trivia.ui.leaveTouchMode
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress

/**
 * The pack list with the remote, against a server running in this process on 127.0.0.1 (which a debug
 * build may reach over plain HTTP, and Android lets an app reach without the local network permission):
 * where the focus starts once the list, a failure or an empty list shows, and that the remote moves it
 * without the focus ever dropping or leaving the screen.
 */
@RunWith(AndroidJUnit4::class)
class PackListFocusTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val server = MockWebServer()

    @Before
    fun startAsARemoteUser() {
        leaveTouchMode()
    }

    @After
    fun stopServer() {
        server.close()
    }

    // Starts the server answering the catalog with [catalog] and makes it the app's server. The server
    // store reads its file when it is first made, which is when the screen first needs it.
    private fun serve(catalog: MockResponse) {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    if (request.url.encodedPath == CATALOG_PATH) catalog else MockResponse.Builder().code(NOT_FOUND).build()
            }
        server.start(InetAddress.getByName(LOOPBACK), 0)
        context
            .getSharedPreferences(ServerStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit(commit = true) { putString(ServerStore.KEY_SERVER_ADDRESS, "http://$LOOPBACK:${server.port}") }
    }

    @Test
    fun pack_list_starts_on_the_first_pack_and_walks_down_the_list() {
        serve(MockResponse.Builder().body(catalogOf(PACKS)).build())

        ActivityScenario.launch(PackListActivity::class.java).use { scenario ->
            scenario.awaitScreen("the first card") { it.currentFocus?.id == R.id.cardPack }

            val walk = scenario.focusWalk(List(PACKS + 1) { KeyEvent.KEYCODE_DPAD_DOWN }, ::positionInList)

            assertEquals((0 until PACKS).toList() + listOf(PACKS - 1, PACKS - 1), walk)
        }
    }

    @Test
    fun pack_list_that_cannot_load_starts_on_retry_and_keeps_the_focus_on_its_buttons() {
        serve(MockResponse.Builder().code(NOT_FOUND).build())

        ActivityScenario.launch(PackListActivity::class.java).use { scenario ->
            scenario.awaitScreen("Retry") { it.currentFocus?.id == R.id.btnRetry }

            val keys =
                listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN)
            val walk = scenario.focusWalk(keys, View::getId)

            assertEquals(listOf(R.id.btnRetry, R.id.btnRetry, R.id.btnUseDefault, R.id.btnOpenSettings, R.id.btnOpenSettings), walk)
        }
    }

    @Test
    fun pack_list_with_no_packs_starts_on_open_settings() {
        serve(MockResponse.Builder().body(catalogOf(0)).build())

        ActivityScenario.launch(PackListActivity::class.java).use { scenario ->
            scenario.awaitScreen("Open settings") { it.currentFocus?.id == R.id.btnOpenSettings }

            val walk = scenario.focusWalk(listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP), View::getId)

            assertEquals(List(3) { R.id.btnOpenSettings }, walk)
        }
    }

    private companion object {
        const val LOOPBACK = "127.0.0.1"
        const val CATALOG_PATH = "/v1/catalog.json"
        const val NOT_FOUND = 404

        // More cards than a TV shows at once, so walking down scrolls the list.
        const val PACKS = 5
    }
}

// Where the focused card sits in the list, counted from the first pack.
private fun positionInList(card: View): Int = (card.parent as RecyclerView).getChildAdapterPosition(card)

private fun catalogOf(packs: Int): String {
    val entries =
        (1..packs).joinToString(",") { n ->
            """{"id": "pack-$n", "title": "Pack $n", "url": "packs/pack-$n.json",""" +
                """ "description": "Questions for a movie night, number $n.", "questionCount": 12, "audience": "Ages 6 and up"}"""
        }
    return """{"schemaVersion": 1, "packs": [$entries]}"""
}
