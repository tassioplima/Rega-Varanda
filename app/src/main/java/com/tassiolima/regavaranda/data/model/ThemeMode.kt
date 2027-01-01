package com.tassiolima.regavaranda.data.model

/** Aparência do app: acompanhar o Android ou fixar claro/escuro. */
enum class ThemeMode {
    SYSTEM, LIGHT, DARK;

    fun isDark(systemIsDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemIsDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        fun fixed(dark: Boolean): ThemeMode = if (dark) DARK else LIGHT
    }
}
