// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.licenses

import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tinkernorth.trivia.databinding.ActivityLicenseTextBinding
import com.tinkernorth.trivia.databinding.ItemLicenseTextBinding
import com.tinkernorth.trivia.di.IoDispatcher
import com.tinkernorth.trivia.ui.common.BaseScreenActivity
import com.tinkernorth.trivia.ui.common.scrollDeltaFor
import com.tinkernorth.trivia.ui.common.setupTriviaToolbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

/**
 * A licence or notice bundled with the app, in full, titled with what it credits. The text is read off the
 * main thread and shown in blocks, so even the two-megabyte notice opens at once; the list holds the focus
 * and the D-pad scrolls it (up and down a third of a screen, the page keys most of one), since on a TV
 * there is nothing else on the screen to move to.
 */
@AndroidEntryPoint
class LicenseTextActivity : BaseScreenActivity() {
    @Inject @IoDispatcher
    lateinit var io: CoroutineDispatcher

    private lateinit var binding: ActivityLicenseTextBinding
    private val blocks = TextBlockAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = setScaffoldContent(ActivityLicenseTextBinding::inflate)
        setupTriviaToolbar(binding.toolbar)
        binding.toolbar.title = intent.getStringExtra(EXTRA_TITLE)
        val text = binding.licenseText
        text.layoutManager = LinearLayoutManager(this)
        text.adapter = blocks
        text.setOnKeyListener { _, keyCode, event -> scrollByKey(keyCode, event) }
        text.requestFocus()
        load(intent.getStringExtra(EXTRA_ASSET_PATH))
    }

    // Only the licences screen opens this one, with a text from the assets' licenses folder.
    private fun load(path: String?) {
        if (path == null || !isLicenseAsset(path)) {
            finish()
            return
        }
        lifecycleScope.launch {
            val text = withContext(io) { readAsset(path) }
            if (text == null) finish() else blocks.submitList(textBlocksOf(text))
        }
    }

    private fun readAsset(path: String): String? =
        try {
            assets.open(path).bufferedReader().use { it.readText() }
        } catch (failure: IOException) {
            Log.w(TAG, "No licence text at $path", failure)
            null
        }

    // Both edges of a scrolling key are taken, so its release never moves the focus off the text.
    private fun scrollByKey(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        val delta = scrollDeltaFor(keyCode, binding.licenseText.height) ?: return false
        if (event.action == KeyEvent.ACTION_DOWN) binding.licenseText.smoothScrollBy(0, delta)
        return true
    }

    private class TextBlockAdapter : ListAdapter<String, TextBlockHolder>(SameBlock) {
        override fun onCreateViewHolder(
            parent: ViewGroup,
            viewType: Int,
        ): TextBlockHolder = TextBlockHolder(ItemLicenseTextBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(
            holder: TextBlockHolder,
            position: Int,
        ) {
            holder.binding.tvTextBlock.text = getItem(position)
        }
    }

    private class TextBlockHolder(
        val binding: ItemLicenseTextBinding,
    ) : RecyclerView.ViewHolder(binding.root)

    // A text is shown once and never changes, so a block is known by its words.
    private object SameBlock : DiffUtil.ItemCallback<String>() {
        override fun areItemsTheSame(
            oldItem: String,
            newItem: String,
        ): Boolean = oldItem == newItem

        override fun areContentsTheSame(
            oldItem: String,
            newItem: String,
        ): Boolean = oldItem == newItem
    }

    companion object {
        const val EXTRA_ASSET_PATH = "extra_asset_path"
        const val EXTRA_TITLE = "extra_title"
        private const val TAG = "LicenseTextActivity"
    }
}
