// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.common

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.navigation.ActivityNavigator
import androidx.navigation.NavGraph
import androidx.navigation.NavGraphNavigator
import androidx.navigation.NavInflater
import androidx.navigation.NavigatorProvider
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.ui.licenses.LicenseTextActivity
import com.tinkernorth.trivia.ui.menu.MainActivity

// Activity destinations can't carry <action> children, so navigate by destination id, not action id.
// Drives ActivityNavigator directly instead of NavController: setGraph() auto-navigates to the start
// destination whenever its back queue is empty, which would stack a spurious main menu under every
// screen opened from another activity.
class TriviaNavigator(
    private val activity: Activity,
    // How a stack reset builds its intent; a test stands in a recorder to read the target screen.
    private val newIntent: (Context, Class<*>) -> Intent = ::Intent,
) {
    private val navigator by lazy { ActivityNavigator(activity) }

    private val graph: NavGraph by lazy(::inflateGraph)

    private fun inflateGraph(): NavGraph {
        val provider =
            NavigatorProvider().apply {
                addNavigator(NavGraphNavigator(this))
                addNavigator(navigator)
            }
        return NavInflater(activity, provider).inflate(R.navigation.nav_graph)
    }

    private fun go(
        destinationId: Int,
        args: Bundle? = null,
    ) {
        navigator.navigate(graph.findNode(destinationId) as ActivityNavigator.Destination, args, null, null)
    }

    /**
     * Back to the main menu, closing this screen and every screen between it and the menu, so leaving
     * the trivia never lands on the pack list and never stacks a second menu.
     */
    fun toMainMenu() {
        reset(StackReset.TO_MAIN_MENU)
        activity.finish()
    }

    fun toPackList() {
        go(R.id.packListActivity)
    }

    /** The trivia: whatever the session coordinator has on, preparing, ready, playing or paused. */
    fun toPlayer() {
        go(R.id.playerActivity)
    }

    /** The end of a trivia, after its last slide: its credits, Play again and Main menu. */
    fun toEnd() {
        go(R.id.endActivity)
    }

    fun toSettings() {
        go(R.id.settingsActivity)
    }

    fun toLicenses() {
        go(R.id.licensesActivity)
    }

    /** A licence text bundled with the app, at [assetPath] in the assets, titled with what it credits. */
    fun toLicenseText(
        assetPath: String,
        title: String,
    ) {
        val args =
            Bundle().apply {
                putString(LicenseTextActivity.EXTRA_ASSET_PATH, assetPath)
                putString(LicenseTextActivity.EXTRA_TITLE, title)
            }
        go(R.id.licenseTextActivity, args)
    }

    fun toDonate() {
        go(R.id.donateActivity)
    }

    private fun reset(reset: StackReset) {
        activity.startActivity(newIntent(activity, reset.target).addFlags(reset.flags))
    }
}

// A launch that resets the back stack, which a nav-graph destination cannot express.
internal enum class StackReset(
    val target: Class<out Activity>,
    val flags: Int,
) {
    // The main menu is the root of the app's task, so CLEAR_TOP drops every screen stacked above it.
    // Without SINGLE_TOP the menu is made again rather than handed the intent, so it shows the trivia
    // as it stands now and puts the focus where a menu opening fresh puts it. When the menu is not in
    // the task at all (the player started from adb), it simply opens.
    TO_MAIN_MENU(MainActivity::class.java, Intent.FLAG_ACTIVITY_CLEAR_TOP),
}
