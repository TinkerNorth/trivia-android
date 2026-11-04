// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.licenses

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tinkernorth.trivia.databinding.ItemLicenseBinding
import com.tinkernorth.trivia.databinding.ItemLicenseSectionBinding
import com.tinkernorth.trivia.ui.common.StringLookup
import com.tinkernorth.trivia.ui.common.UiText
import com.tinkernorth.trivia.ui.common.resolve
import com.tinkernorth.trivia.ui.common.scaleOnFocus

/**
 * The licences screen's rows: section eyebrows, and a focusable card per credit, so the remote walks the
 * whole list one credit at a time. A credit with something to open takes the click; one without stays
 * focusable but takes none.
 */
class LicensesAdapter(
    private val strings: StringLookup,
    private val onOpen: (LicenseRow.Credit) -> Unit,
) : ListAdapter<LicenseRow, RecyclerView.ViewHolder>(SameRow) {
    override fun getItemViewType(position: Int): Int =
        when (getItem(position)) {
            is LicenseRow.Section -> SECTION
            is LicenseRow.Credit -> CREDIT
        }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == SECTION) {
            SectionHolder(ItemLicenseSectionBinding.inflate(inflater, parent, false))
        } else {
            val binding = ItemLicenseBinding.inflate(inflater, parent, false)
            binding.root.scaleOnFocus()
            CreditHolder(binding)
        }
    }

    override fun onBindViewHolder(
        holder: RecyclerView.ViewHolder,
        position: Int,
    ) {
        when (val row = getItem(position)) {
            is LicenseRow.Section -> (holder as SectionHolder).binding.tvLicenseSection.setText(row.title)
            is LicenseRow.Credit -> bindCredit((holder as CreditHolder).binding, row)
        }
    }

    // setOnClickListener makes a view clickable again even with null, so the listener goes before the flag.
    private fun bindCredit(
        binding: ItemLicenseBinding,
        credit: LicenseRow.Credit,
    ) {
        binding.tvCreditTitle.text = credit.title.resolve(strings)
        binding.tvCreditAbout.show(credit.about)
        binding.tvCreditLicense.show(credit.license)
        binding.tvCreditUrl.show(credit.url?.let(UiText::Verbatim))
        val root = binding.root
        if (credit.opens != null) {
            root.setOnClickListener { onOpen(credit) }
        } else {
            root.setOnClickListener(null)
            root.isClickable = false
        }
        root.isFocusable = true
    }

    private fun TextView.show(line: UiText?) {
        isVisible = line != null
        text = line?.resolve(strings)
    }

    class SectionHolder(
        val binding: ItemLicenseSectionBinding,
    ) : RecyclerView.ViewHolder(binding.root)

    class CreditHolder(
        val binding: ItemLicenseBinding,
    ) : RecyclerView.ViewHolder(binding.root)

    private object SameRow : DiffUtil.ItemCallback<LicenseRow>() {
        override fun areItemsTheSame(
            oldItem: LicenseRow,
            newItem: LicenseRow,
        ): Boolean = oldItem.key == newItem.key

        override fun areContentsTheSame(
            oldItem: LicenseRow,
            newItem: LicenseRow,
        ): Boolean = oldItem == newItem
    }

    private companion object {
        const val SECTION = 0
        const val CREDIT = 1
    }
}
