package com.subaruflugle.wchat

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

object Prefs {
    private const val FILE = "wchat"
    private const val THEME = "theme"

    fun theme(ctx: Context): String =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(THEME, "dark") ?: "dark"

    fun setTheme(ctx: Context, value: String) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(THEME, value).apply()
    }

    fun apply(ctx: Context) {
        AppCompatDelegate.setDefaultNightMode(
            if (theme(ctx) == "light") {
                AppCompatDelegate.MODE_NIGHT_NO
            } else {
                AppCompatDelegate.MODE_NIGHT_YES
            }
        )
    }
}
