// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.packs

import android.view.KeyEvent
import android.view.View
import android.widget.TimePicker
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.ui.awaitScreen
import com.tinkernorth.trivia.ui.focusWalk
import com.tinkernorth.trivia.ui.leaveTouchMode
import com.tinkernorth.trivia.ui.settings.SettingsActivity
import com.tinkernorth.trivia.ui.settings.SettingsViewModel
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    private var previousServer: String? = null
    private val server = MockWebServer()

    @Before
    fun startAsARemoteUser() {
        leaveTouchMode()
    }

    @After
    fun stopServer() {
        try {
            previousServer?.let { previous -> withSettings { it.changeServer(previous) } }
        } finally {
            server.close()
        }
    }

    private fun withSettings(block: (SettingsViewModel) -> Unit) {
        ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
            scenario.onActivity { block(ViewModelProvider(it)[SettingsViewModel::class.java]) }
        }
    }

    // Select the loopback through Settings so an existing ServerStore and a new process both see it.
    private fun serve(catalog: MockResponse) {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    if (request.url.encodedPath == CATALOG_PATH) catalog else MockResponse.Builder().code(NOT_FOUND).build()
            }
        server.start(InetAddress.getByName(LOOPBACK), 0)
        withSettings { settings ->
            previousServer = settings.uiState.value.server.address
            settings.changeServer("http://$LOOPBACK:${server.port}")
        }
    }

    @Test
    fun pack_list_starts_on_the_first_pack_and_walks_down_the_list() {
        serve(MockResponse.Builder().body(catalogOf(PACKS)).build())

        ActivityScenario.launch(PackListActivity::class.java).use { scenario ->
            scenario.awaitScreen("the starter and remote packs") {
                it.currentFocus?.id == R.id.cardPack && it.findViewById<RecyclerView>(R.id.packList).adapter?.itemCount == PACKS + 1
            }

            val walk = scenario.focusWalk(List(PACKS + 1) { KeyEvent.KEYCODE_DPAD_DOWN }, ::positionInList)

            assertEquals((0..PACKS).toList() + PACKS, walk)
        }
    }

    @Test
    fun failed_catalog_keeps_the_starter_focused_and_retry_reachable() {
        serve(MockResponse.Builder().code(NOT_FOUND).build())
        ActivityScenario.launch(PackListActivity::class.java).use { scenario ->
            scenario.awaitScreen("starter beside recovery actions") {
                it.currentFocus?.id == R.id.cardPack && it.findViewById<View>(R.id.btnRetry).isShown
            }
            val walk = scenario.focusWalk(listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN), View::getId)
            assertTrue(walk[1] == R.id.btnRetry || walk[1] == R.id.btnOpenSettings)
            assertEquals(R.id.cardPack, walk.last())
        }
    }

    @Test
    fun empty_catalog_still_opens_the_time_picker_and_rotating_preserves_the_choice() {
        serve(MockResponse.Builder().body(catalogOf(0)).build())
        ActivityScenario.launch(PackListActivity::class.java).use { scenario ->
            scenario.awaitScreen("starter") { it.currentFocus?.id == R.id.cardPack }
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
            scenario.awaitScreen("movie start time") { movieTimeIn(it) != null }
            scenario.onActivity {
                requireNotNull(movieTimeIn(it)).apply {
                    hour = 19
                    minute = 45
                }
            }
            scenario.recreate()
            scenario.awaitScreen("restored movie start time") { movieTimeIn(it)?.minute == 45 && movieTimeIn(it)?.hour == 19 }
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            scenario.awaitScreen("pack picker") { movieTimeIn(it) == null && it.currentFocus?.id == R.id.cardPack }
        }
    }

    private fun movieTimeIn(screen: PackListActivity): TimePicker? =
        (screen.supportFragmentManager.findFragmentByTag(MovieTimeDialog.RESULT) as? MovieTimeDialog)
            ?.dialog
            ?.findViewById(R.id.movieTime)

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
