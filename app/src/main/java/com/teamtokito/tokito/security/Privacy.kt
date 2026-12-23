package com.teamtokito.tokito.security

import android.content.Context

/**
 * Message text is not kept by default: a notification is read, turned into a commitment or a threat
 * verdict, and only the result and a hashed indicator stay on the phone. The owner can opt back in.
 */
object Privacy {
    private const val KEY = "keep_message_text"
    fun keepMessageText(context: Context) = context.getSharedPreferences("tokito_prefs", 0).getBoolean(KEY, false)
    fun setKeepMessageText(context: Context, keep: Boolean) = context.getSharedPreferences("tokito_prefs", 0).edit().putBoolean(KEY, keep).apply()
    /** The text to store: the message when the owner opted in, otherwise nothing. */
    fun storable(context: Context, text: String) = storable(keepMessageText(context), text)
    fun storable(keep: Boolean, text: String) = if (keep) text else ""
}
