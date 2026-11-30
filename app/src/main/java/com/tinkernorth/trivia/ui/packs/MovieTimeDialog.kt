// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.packs

import android.app.Dialog
import android.os.Bundle
import android.text.format.DateFormat
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.databinding.DialogMovieTimeBinding
import java.util.Calendar
import java.util.Date
import java.util.concurrent.TimeUnit

/** Keeps the chosen instant through rotation, including when the selected minute passes with the dialog open. */
class MovieTimeDialog : DialogFragment() {
    private var movieStartsAtMs = 0L

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        val builder = MaterialAlertDialogBuilder(context)
        val binding = DialogMovieTimeBinding.inflate(layoutInflater.cloneInContext(builder.context))
        val clock = Calendar.getInstance()
        clock.timeInMillis =
            savedInstanceState?.getLong(DEADLINE) ?: minuteStart(clock.timeInMillis + TimeUnit.MINUTES.toMillis(SUGGESTED_MINUTES))
        movieStartsAtMs = clock.timeInMillis
        binding.tvPack.text = requireArguments().getString(TITLE)
        binding.movieTime.apply {
            setIs24HourView(DateFormat.is24HourFormat(context))
            hour = clock.get(Calendar.HOUR_OF_DAY)
            minute = clock.get(Calendar.MINUTE)
            setOnTimeChangedListener { _, hour, minute ->
                movieStartsAtMs = nextMovieStart(System.currentTimeMillis(), hour, minute)
                renderTime(binding)
            }
        }
        renderTime(binding)
        return builder
            .setTitle(R.string.movie_time_title)
            .setView(binding.root)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.movie_time_start, null)
            .create()
            .apply {
                setOnShowListener {
                    getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        binding.movieTime.clearFocus()
                        if (movieStartsAtMs <= System.currentTimeMillis()) {
                            binding.tvUntil.setText(R.string.movie_time_passed)
                        } else {
                            val result = Bundle(requireArguments()).apply { putLong(DEADLINE, movieStartsAtMs) }
                            parentFragmentManager.setFragmentResult(RESULT, result)
                            dismiss()
                        }
                    }
                }
            }
    }

    private fun renderTime(binding: DialogMovieTimeBinding) {
        val now = System.currentTimeMillis()
        val instant = Date(movieStartsAtMs)
        val time = DateFormat.getTimeFormat(requireContext()).format(instant)
        binding.tvUntil.text =
            when {
                movieStartsAtMs <= now -> getString(R.string.movie_time_passed)
                isOnLocalDay(movieStartsAtMs, now) -> getString(R.string.movie_time_today, time)
                isOnLocalDay(movieStartsAtMs, now, daysAhead = 1) -> getString(R.string.movie_time_tomorrow, time)
                else -> getString(R.string.movie_time_date, time, DateFormat.getMediumDateFormat(requireContext()).format(instant))
            }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(DEADLINE, movieStartsAtMs)
    }

    companion object {
        internal const val RESULT = "movie-start-time"
        private const val PACK = "pack"
        private const val TITLE = "title"
        private const val SOURCE = "source"
        private const val DEADLINE = "deadline"
        private const val SUGGESTED_MINUTES = 30L

        internal fun forPack(card: PackCard): MovieTimeDialog =
            MovieTimeDialog().apply {
                arguments =
                    Bundle().apply {
                        putString(PACK, card.id)
                        putString(TITLE, card.title)
                        putString(SOURCE, card.catalogUrl)
                    }
            }

        internal fun request(result: Bundle): ShowRequest =
            ShowRequest(requireNotNull(result.getString(PACK)), requireNotNull(result.getString(SOURCE)), result.getLong(DEADLINE))
    }
}
