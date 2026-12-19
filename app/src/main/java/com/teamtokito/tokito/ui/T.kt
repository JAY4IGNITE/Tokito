package com.teamtokito.tokito.ui

import androidx.annotation.StringRes

/** Looks a string up in the app's chosen language from anywhere (composable or not): `T.s(R.string.x, arg)`. */
object T {
    fun s(@StringRes id: Int, vararg args: Any): String = AppLanguage.localized().getString(id, *args)
}
