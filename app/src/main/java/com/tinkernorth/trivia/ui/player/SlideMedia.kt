// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.player

import android.graphics.Bitmap
import android.graphics.Typeface
import com.tinkernorth.trivia.source.media.BitmapLoader
import com.tinkernorth.trivia.source.media.TypefaceLoader
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.WeakHashMap

/**
 * Hands the artboard its pictures and its theme's fonts: at once when they are loaded already (the
 * session decodes the next slide's pictures ahead), otherwise from a load on the IO dispatcher that
 * answers on the main thread. Each [target] wants one file at a time: asking again for the same one
 * changes nothing, and asking for another cancels the load of the last, so a picture meant for one
 * slide never lands on the next.
 */
class SlideMedia(
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
    private val bitmaps: BitmapLoader,
    private val typefaces: TypefaceLoader,
) {
    private val wanted = WeakHashMap<Any, File?>()
    private val loads = WeakHashMap<Any, Job>()

    /** Shows [file]'s picture through [show] for [target]; null for no file, or one that does not decode. */
    fun picture(
        target: Any,
        file: File?,
        show: (Bitmap?) -> Unit,
    ) = deliver(target, file, bitmaps::peek, bitmaps::load, show)

    /** Applies [file]'s font through [show] for [target]; null for the app's own fonts. */
    fun typeface(
        target: Any,
        file: File?,
        show: (Typeface?) -> Unit,
    ) = deliver(target, file, typefaces::peek, typefaces::load, show)

    private fun <T : Any> deliver(
        target: Any,
        file: File?,
        peek: (File) -> T?,
        load: (File) -> T?,
        show: (T?) -> Unit,
    ) {
        if (wanted.containsKey(target) && wanted[target] == file) return
        wanted[target] = file
        loads.remove(target)?.cancel()
        val ready = file?.let(peek)
        if (file == null || ready != null) {
            show(ready)
            return
        }
        show(null)
        loads[target] = scope.launch { show(withContext(io) { load(file) }) }
    }
}
