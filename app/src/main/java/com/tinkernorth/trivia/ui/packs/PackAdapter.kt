// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.packs

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.databinding.ItemPackBinding
import com.tinkernorth.trivia.source.media.CoverLoader
import com.tinkernorth.trivia.ui.common.StringLookup
import com.tinkernorth.trivia.ui.common.resolve
import com.tinkernorth.trivia.ui.common.scaleOnFocus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The pack cards. Each pack keeps its item id for as long as the list lives, and a new list is diffed
 * against the one on screen, so a refreshed catalog moves cards rather than rebuilding them and the
 * focused card keeps the focus. A cover already decoded shows at once; any other is loaded in [scope]
 * and shown if its card still holds that pack when it arrives.
 */
class PackAdapter(
    private val strings: StringLookup,
    private val covers: CoverLoader,
    private val scope: CoroutineScope,
    private val onPick: (PackCard) -> Unit,
) : ListAdapter<PackCard, PackAdapter.PackHolder>(SamePack) {
    private val itemIds = mutableMapOf<String, Long>()

    init {
        setHasStableIds(true)
    }

    override fun getItemId(position: Int): Long = itemIds.getOrPut(getItem(position).id) { itemIds.size.toLong() }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): PackHolder {
        val binding = ItemPackBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        binding.root.scaleOnFocus()
        return PackHolder(binding)
    }

    override fun onBindViewHolder(
        holder: PackHolder,
        position: Int,
    ) {
        val card = getItem(position)
        val binding = holder.binding
        binding.tvPackTitle.text = card.title
        binding.metadata.tvPackDescription.isVisible = card.description != null
        binding.metadata.tvPackDescription.text = card.description
        binding.metadata.tvPackDetails.isVisible = card.details != null
        binding.metadata.tvPackDetails.text = card.details?.resolve(strings)
        binding.metadata.tvPackNotice.setText(card.availability)
        binding.packContent.alpha = if (card.playable) 1f else UNPLAYABLE_ALPHA
        bindCover(holder, card)
        bindPick(binding, card)
    }

    override fun onViewRecycled(holder: PackHolder) {
        holder.cover?.cancel()
        holder.cover = null
    }

    private fun bindCover(
        holder: PackHolder,
        card: PackCard,
    ) {
        val view = holder.binding.ivCover
        holder.cover?.cancel()
        holder.cover = null
        view.isVisible = card.coverSpace
        val url = card.cover
        val decoded = url?.let(covers::peek)
        view.setImageBitmap(decoded)
        // The cached bitmap shows at once while the loader checks freshness and card size off the main thread.
        if (url == null) return
        val widthPx = view.resources.getDimensionPixelSize(R.dimen.pack_cover_width)
        val heightPx = view.resources.getDimensionPixelSize(R.dimen.pack_cover_height)
        holder.cover = scope.launch { covers.load(url, widthPx, heightPx)?.let(view::setImageBitmap) }
    }

    // A pack that cannot be played stays focusable, so the remote can reach it, read why and scroll
    // past it, but it takes no click. setOnClickListener makes a view clickable again even with null,
    // so the listener goes before the flag.
    private fun bindPick(
        binding: ItemPackBinding,
        card: PackCard,
    ) {
        val root = binding.root
        if (card.playable) {
            root.setOnClickListener { onPick(card) }
        } else {
            root.setOnClickListener(null)
            root.isClickable = false
        }
        root.isFocusable = true
    }

    class PackHolder(
        val binding: ItemPackBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        // The cover on its way to this card; cancelled when the card is bound to another pack or recycled.
        var cover: Job? = null
    }

    private object SamePack : DiffUtil.ItemCallback<PackCard>() {
        override fun areItemsTheSame(
            oldItem: PackCard,
            newItem: PackCard,
        ): Boolean = oldItem.id == newItem.id

        override fun areContentsTheSame(
            oldItem: PackCard,
            newItem: PackCard,
        ): Boolean = oldItem == newItem
    }

    private companion object {
        // Dims the words of a pack that cannot be played; its card and focus ring keep full strength.
        const val UNPLAYABLE_ALPHA = 0.5f
    }
}
