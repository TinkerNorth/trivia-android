// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.ui.settings

import android.content.DialogInterface
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tinkernorth.trivia.R
import com.tinkernorth.trivia.core.net.AddressProblem
import com.tinkernorth.trivia.core.net.ServerAddress
import com.tinkernorth.trivia.databinding.DialogServerBinding
import com.tinkernorth.trivia.source.store.ServerState

/**
 * The server dialog: the address field prefilled with the address of [server] (or with [typed], what the
 * host had typed before the screen was made again), its cursor at the end and the keyboard left closed
 * until the host opens it (on a TV, by pressing the field, since the keyboard covers most of the screen).
 * The field has the focus as the dialog opens. Save, the keyboard's Done and a keyboard's Enter all hand
 * the text to [onSave]; an address it cannot use keeps the dialog open with what to fix under the field.
 * Use the default server is offered while another server is in use.
 */
internal fun SettingsActivity.showServerDialog(
    server: ServerState,
    typed: String?,
    onSave: (String) -> ServerAddress,
    onUseDefault: () -> Unit,
): AlertDialog {
    val builder = MaterialAlertDialogBuilder(this)
    val content = DialogServerBinding.inflate(LayoutInflater.from(builder.context))
    val field = content.etServerAddress
    field.setText(typed ?: server.address)
    builder
        .setTitle(R.string.settings_change_server)
        .setView(content.root)
        // Wired once the dialog shows: a builder's button always closes the dialog, and an unusable
        // address has to keep it open.
        .setPositiveButton(R.string.action_save, null)
        .setNegativeButton(R.string.action_cancel, null)
    if (!server.isDefault) builder.setNeutralButton(R.string.action_use_default_server) { _, _ -> onUseDefault() }
    val dialog = builder.create()
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
    val save = { save(dialog, content, onSave) }
    field.setOnEditorActionListener { _, actionId, event ->
        when (editorKeyOutcome(actionId, event?.keyCode, event?.action)) {
            EditorKey.Save -> save()
            EditorKey.Swallow -> Unit
            EditorKey.Pass -> return@setOnEditorActionListener false
        }
        true
    }
    // An edit answers the error, so it goes until the next save says otherwise.
    field.doAfterTextChanged { content.serverAddressLayout.error = null }
    dialog.setOnShowListener {
        dialog.getButton(DialogInterface.BUTTON_POSITIVE)?.setOnClickListener { save() }
        field.requestFocus()
        field.setSelection(field.length())
    }
    dialog.show()
    return dialog
}

/** What the host has typed into a server dialog that is showing, kept while the screen is made again. */
internal fun AlertDialog.typedServerAddress(): String? {
    val field = findViewById<TextView>(R.id.etServerAddress) ?: return null
    return field.text.toString()
}

private fun save(
    dialog: AlertDialog,
    content: DialogServerBinding,
    onSave: (String) -> ServerAddress,
) {
    val typed = content.etServerAddress.text ?: ""
    when (val address = onSave(typed.toString())) {
        is ServerAddress.Valid -> dialog.dismiss()
        is ServerAddress.Invalid -> content.serverAddressLayout.error = dialog.context.getString(addressProblemMessageOf(address.problem))
    }
}

/** What a keyboard action or key in the address field does. */
internal enum class EditorKey {
    Save,

    // Taken without doing anything, so the field neither breaks the line nor moves the focus.
    Swallow,

    // Left to the field.
    Pass,
}

/**
 * Done on the on-screen keyboard saves, and so does Enter on a real keyboard as it goes down; its release
 * is swallowed, so the address is not saved twice and the focus stays put.
 */
internal fun editorKeyOutcome(
    actionId: Int,
    keyCode: Int?,
    keyAction: Int?,
): EditorKey {
    val isEnter = keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
    return when {
        actionId == EditorInfo.IME_ACTION_DONE -> EditorKey.Save
        !isEnter -> EditorKey.Pass
        keyAction == KeyEvent.ACTION_DOWN -> EditorKey.Save
        else -> EditorKey.Swallow
    }
}

/** What to fix in a server address that cannot be used, said under the server dialog's field. */
@StringRes
internal fun addressProblemMessageOf(problem: AddressProblem): Int =
    when (problem) {
        AddressProblem.Blank -> R.string.server_error_blank
        AddressProblem.NotAWebAddress -> R.string.server_error_not_a_web_address
        AddressProblem.UnsupportedScheme -> R.string.server_error_scheme
        AddressProblem.CleartextNotAllowed -> R.string.server_error_cleartext
        AddressProblem.NoHost -> R.string.server_error_no_host
        AddressProblem.UserInfo -> R.string.server_error_user_info
        AddressProblem.QueryOrFragment -> R.string.server_error_query
        AddressProblem.InvalidCharacters -> R.string.server_error_characters
    }
