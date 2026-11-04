// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.licenses

import android.os.Bundle
import android.util.Log
import androidx.core.view.doOnNextLayout
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.databinding.ActivityLicensesBinding
import com.tinkernorth.trivia.di.IoDispatcher
import com.tinkernorth.trivia.ui.common.BaseScreenActivity
import com.tinkernorth.trivia.ui.common.ContextStringLookup
import com.tinkernorth.trivia.ui.common.TriviaNavigator
import com.tinkernorth.trivia.ui.common.openLink
import com.tinkernorth.trivia.ui.common.resolve
import com.tinkernorth.trivia.ui.common.setupTriviaToolbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Inject

/**
 * The open source licences, reached from Settings: the media and the model the app bundles, then the
 * libraries this build ships (its flavor's licences list), each with its licence by name and address as
 * plain text, since a TV has no browser. Picking a credit opens its licence: a text bundled with the app
 * on the licence text screen, or the licence's web page, as a QR code first on a TV. The focus starts on
 * the first credit.
 */
@AndroidEntryPoint
class LicensesActivity : BaseScreenActivity() {
    @Inject lateinit var json: Json

    @Inject @IoDispatcher
    lateinit var io: CoroutineDispatcher

    private val nav by lazy { TriviaNavigator(this) }
    private lateinit var binding: ActivityLicensesBinding
    private lateinit var strings: ContextStringLookup

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = setScaffoldContent(ActivityLicensesBinding::inflate)
        setupTriviaToolbar(binding.toolbar)
        strings = ContextStringLookup(this)
        val rows = LicensesAdapter(strings, ::open)
        binding.licenseList.layoutManager = LinearLayoutManager(this)
        binding.licenseList.adapter = rows
        lifecycleScope.launch {
            val list = withContext(io) { readRows() }
            // Made again, the list keeps the focus where the host left it.
            rows.submitList(list) { if (savedInstanceState == null) focusFirstCredit(list) }
        }
    }

    private fun readRows(): List<LicenseRow> {
        val hasLiteRtNotices =
            assets.list(LicenseAssets.LITERT_NOTICES.substringBeforeLast('/')).orEmpty().any {
                it == LicenseAssets.LITERT_NOTICES.substringAfterLast('/')
            }
        return licenseRowsOf(readManifest(), hasLiteRtNotices, getString(R.string.url_cc_by_4), getString(R.string.url_apache_2))
    }

    // Every build carries its list; should it ever be missing or unreadable, the bundled credits still show.
    private fun readManifest(): LicenseManifest =
        try {
            val text = assets.open(LicenseAssets.MANIFEST).bufferedReader().use { it.readText() }
            json.decodeFromString(LicenseManifest.serializer(), text)
        } catch (failure: IOException) {
            Log.w(TAG, "No licences list in this build", failure)
            LicenseManifest()
        } catch (failure: SerializationException) {
            Log.w(TAG, "Unreadable licences list", failure)
            LicenseManifest()
        }

    private fun open(credit: LicenseRow.Credit) {
        val title = credit.title.resolve(strings)
        when (val link = credit.opens) {
            is LicenseLink.Web -> openLink(link.url, title)
            is LicenseLink.Text -> nav.toLicenseText(link.assetPath, title)
            null -> Unit
        }
    }

    // The cards are laid out a frame after the list arrives, so the first one may not exist yet.
    private fun focusFirstCredit(list: List<LicenseRow>) {
        val position = list.indexOfFirst { it is LicenseRow.Credit }.takeIf { it >= 0 } ?: return
        val view = binding.licenseList
        val first = view.layoutManager?.findViewByPosition(position)
        if (first != null) {
            first.requestFocus()
        } else {
            view.doOnNextLayout { view.layoutManager?.findViewByPosition(position)?.requestFocus() }
        }
    }

    private companion object {
        const val TAG = "LicensesActivity"
    }
}
