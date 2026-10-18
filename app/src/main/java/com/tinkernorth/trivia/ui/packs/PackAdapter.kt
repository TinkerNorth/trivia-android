// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.packs

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tinkernorth.trivia.databinding.ItemPackBinding
import com.tinkernorth.trivia.ui.common.StringLookup
import com.tinkernorth.trivia.ui.common.resolve
import com.tinkernorth.trivia.ui.common.scaleOnFocus

/**
 * The pack cards. Each pack keeps its item id for as long as the list lives, and a new list is diffed
 * against the one on screen, so a refreshed catalog moves cards rather than rebuilding them and the
 * focused card keeps the focus.
 */
class PackAdapter(
    private val strings: StringLookup,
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
        binding.tvPackDescription.isVisible = card.description != null
        binding.tvPackDescription.text = card.description
        binding.tvPackDetails.isVisible = card.details != null
        binding.tvPackDetails.text = card.details?.resolve(strings)
        binding.tvPackNotice.isVisible = !card.playable
        binding.packContent.alpha = if (card.playable) 1f else UNPLAYABLE_ALPHA
        bindPick(binding, card)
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
    ) : RecyclerView.ViewHolder(binding.root)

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
