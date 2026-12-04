package br.com.chavepixvalor.data

import android.content.Context

class ThemePreferences(private val context: Context) {

    private val preferences = context.applicationContext
        .getSharedPreferences("app_theme", Context.MODE_PRIVATE)

    private companion object {
        const val PREFERENCES_NAME = "app_theme"
        const val KEY_THEME = "app_theme"
        const val VALUE_LIGHT = "light"
        const val VALUE_DARK = "dark"
    }

    val isDark: Boolean
        get() = preferences.getString(KEY_THEME, VALUE_LIGHT) == VALUE_DARK

    fun setDark(dark: Boolean) {
        preferences.edit()
            .putString(KEY_THEME, if (dark) VALUE_DARK else VALUE_LIGHT)
            .apply()
    }
}
