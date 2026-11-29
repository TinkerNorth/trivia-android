// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.licenses

import androidx.annotation.StringRes
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.ui.common.UiText

/** One row of the licences screen: a section's eyebrow, or one credit. */
sealed interface LicenseRow {
    // Stable across lists, so the adapter can tell rows apart.
    val key: String

    data class Section(
        @param:StringRes val title: Int,
    ) : LicenseRow {
        override val key: String get() = "section:$title"
    }

    /**
     * What is credited ([title]), a line on what it is or who made it ([about]), its licence by name
     * ([license]) and, when the licence lives on the web, its address ([url]), all as plain text since a
     * TV has no browser to follow them in. [opens] is what picking the row shows, if anything.
     */
    data class Credit(
        override val key: String,
        val title: UiText,
        val about: UiText?,
        val license: UiText?,
        val url: String?,
        val opens: LicenseLink?,
    ) : LicenseRow
}

/** What picking a credit shows: a licence's web page (as a QR code first on a TV), or a text bundled with the app. */
sealed interface LicenseLink {
    data class Web(
        val url: String,
    ) : LicenseLink

    data class Text(
        val assetPath: String,
    ) : LicenseLink
}

/** Where the bundled texts live in the app's assets. */
object LicenseAssets {
    const val TRIVIA_LGPL = "licenses/trivia/LGPL-3.0.txt"
    const val TRIVIA_GPL = "licenses/trivia/GPL-3.0.txt"
    const val MANIFEST = "licenses/licenses.json"
    const val NORD_LICENSE = "licenses/nord/Nord-MIT.txt"
    const val INTER_LICENSE = "licenses/fonts/Inter-OFL.txt"
    const val ROBOTO_MONO_LICENSE = "licenses/fonts/RobotoMono-OFL.txt"
    const val LITERT_NOTICES = "licenses/litert/THIRD_PARTY_NOTICE.txt"
}

/**
 * The licences screen: the media and the model bundled with the app, then [manifest]'s libraries. The
 * on-device segmentation runtime's third-party notices are listed once [hasLiteRtNotices], when the
 * build carries that text. [ccBy4Url] and [apache2Url] are the licences' web addresses.
 */
fun licenseRowsOf(
    manifest: LicenseManifest,
    hasLiteRtNotices: Boolean,
    ccBy4Url: String,
    apache2Url: String,
): List<LicenseRow> =
    listOf(LicenseRow.Section(R.string.licenses_section_media)) +
        bundledCreditsOf(hasLiteRtNotices, ccBy4Url, apache2Url) +
        LicenseRow.Section(R.string.app_name) +
        textCredit("trivia:lgpl", R.string.licenses_lgpl_3, LicenseAssets.TRIVIA_LGPL) +
        textCredit("trivia:gpl", R.string.licenses_gpl_3, LicenseAssets.TRIVIA_GPL) +
        LicenseRow.Section(R.string.licenses_section_libraries) +
        manifest.libraries.map(::libraryCreditOf)

private fun bundledCreditsOf(
    hasLiteRtNotices: Boolean,
    ccBy4Url: String,
    apache2Url: String,
): List<LicenseRow.Credit> =
    listOfNotNull(
        fontCredit("font:inter", R.string.licenses_inter, LicenseAssets.INTER_LICENSE),
        fontCredit("font:roboto-mono", R.string.licenses_roboto_mono, LicenseAssets.ROBOTO_MONO_LICENSE),
        LicenseRow.Credit(
            key = "palette:nord",
            title = UiText.Res(R.string.licenses_nord),
            about = null,
            license = UiText.Res(R.string.licenses_mit),
            url = null,
            opens = LicenseLink.Text(LicenseAssets.NORD_LICENSE),
        ),
        LicenseRow.Credit(
            key = "music:sneaky-snitch",
            title = UiText.Res(R.string.licenses_music),
            about = UiText.Res(R.string.player_bundled_music_credit),
            license = UiText.Res(R.string.licenses_cc_by_4),
            url = ccBy4Url,
            opens = LicenseLink.Web(ccBy4Url),
        ),
        LicenseRow.Credit(
            key = "model:selfie-segmentation",
            title = UiText.Res(R.string.licenses_model),
            about = UiText.Res(R.string.licenses_model_about),
            license = UiText.Res(R.string.licenses_apache_2),
            url = apache2Url,
            opens = LicenseLink.Web(apache2Url),
        ),
        LicenseRow
            .Credit(
                key = "notices:litert",
                title = UiText.Res(R.string.licenses_litert_notices),
                about = UiText.Res(R.string.licenses_litert_notices_about),
                license = null,
                url = null,
                opens = LicenseLink.Text(LicenseAssets.LITERT_NOTICES),
            ).takeIf { hasLiteRtNotices },
    )

private fun textCredit(
    key: String,
    @StringRes name: Int,
    asset: String,
): LicenseRow.Credit =
    LicenseRow.Credit(
        key = key,
        title = UiText.Res(name),
        about = null,
        license = null,
        url = null,
        opens = LicenseLink.Text(asset),
    )

private fun fontCredit(
    key: String,
    @StringRes name: Int,
    licenseAsset: String,
): LicenseRow.Credit =
    LicenseRow.Credit(
        key = key,
        title = UiText.Res(name),
        about = UiText.Res(R.string.licenses_font_about),
        license = UiText.Res(R.string.licenses_ofl),
        url = null,
        opens = LicenseLink.Text(licenseAsset),
    )

// A library's licences by name, one after another; picking it opens the first licence that has an address.
private fun libraryCreditOf(library: LibraryCredit): LicenseRow.Credit {
    val names = library.licenses.mapNotNull { it.name }
    val url = library.licenses.firstNotNullOfOrNull { it.url }
    return LicenseRow.Credit(
        key = "library:${library.group}:${library.artifact}",
        title = UiText.Verbatim(library.name),
        about = UiText.Verbatim("${library.group}:${library.artifact} ${library.version}"),
        license = names.takeIf { it.isNotEmpty() }?.let { UiText.Verbatim(it.joinToString(LICENSE_SEPARATOR)) },
        url = url,
        opens = url?.let(LicenseLink::Web),
    )
}

private const val LICENSE_SEPARATOR = "; "
