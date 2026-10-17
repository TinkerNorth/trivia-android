// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.store

import android.content.Context
import android.content.SharedPreferences
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot

// Map-backed SharedPreferences double for store tests: one backing map per Context, whatever file a
// store opens (verifyOnlyPrefsFile checks which). Like the platform's SharedPreferences, a typed read
// of a value of another type throws ClassCastException.
internal fun mapBackedPrefs(seed: MutableMap<String, Any?>? = null): Pair<Context, MutableMap<String, Any?>> {
    val store: MutableMap<String, Any?> = seed ?: mutableMapOf()
    val prefs = mockk<SharedPreferences>(relaxed = true)
    val editor = editorOver(store)
    every { prefs.getString(any(), any()) } answers { stored<String?>(store[firstArg()], secondArg()) }
    every { prefs.getBoolean(any(), any()) } answers { stored<Boolean>(store[firstArg()], secondArg()) }
    every { prefs.getLong(any(), any()) } answers { stored<Long>(store[firstArg()], secondArg()) }
    every { prefs.getInt(any(), any()) } answers { stored<Int>(store[firstArg()], secondArg()) }
    every { prefs.contains(any()) } answers { store.containsKey(firstArg()) }
    every { prefs.edit() } returns editor
    every { prefs.all } answers { store.toMap() }

    val context = mockk<Context>(relaxed = true)
    every { context.getSharedPreferences(any(), any()) } returns prefs
    return context to store
}

private fun editorOver(store: MutableMap<String, Any?>): SharedPreferences.Editor {
    val editor = mockk<SharedPreferences.Editor>(relaxed = true)
    val key = slot<String>()
    val text = slot<String?>()
    every { editor.putString(capture(key), captureNullable(text)) } answers {
        store[key.captured] = text.captured
        editor
    }
    val flag = slot<Boolean>()
    every { editor.putBoolean(capture(key), capture(flag)) } answers {
        store[key.captured] = flag.captured
        editor
    }
    val long = slot<Long>()
    every { editor.putLong(capture(key), capture(long)) } answers {
        store[key.captured] = long.captured
        editor
    }
    val int = slot<Int>()
    every { editor.putInt(capture(key), capture(int)) } answers {
        store[key.captured] = int.captured
        editor
    }
    every { editor.remove(capture(key)) } answers {
        store.remove(key.captured)
        editor
    }
    every { editor.commit() } returns true
    return editor
}

// The platform casts what it holds to the type asked for, so a value of another type throws.
private inline fun <reified T> stored(
    value: Any?,
    default: T,
): T = if (value == null) default else value as T
