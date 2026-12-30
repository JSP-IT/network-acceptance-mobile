package fi.jspit.networkacceptance.data

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class Language(val tag: String) { SYSTEM(""), FINNISH("fi"), ENGLISH("en") }

data class Preferences(val theme: ThemeMode = ThemeMode.SYSTEM, val saveWifiName: Boolean = false)

/** Settings kept on the phone. Android keeps the language (per-app language) through AppCompat. */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(
        Preferences(
            theme = ThemeMode.entries.find { it.name == prefs.getString("theme", null) } ?: ThemeMode.SYSTEM,
            saveWifiName = prefs.getBoolean("wifi_name", false),
        ),
    )

    val preferences: StateFlow<Preferences> = state.asStateFlow()

    fun update(change: (Preferences) -> Preferences) {
        val next = change(state.value)
        prefs.edit {
            putString("theme", next.theme.name)
            putBoolean("wifi_name", next.saveWifiName)
        }
        state.value = next
    }

    val language: Language
        get() {
            val tag = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-')
            return Language.entries.find { it.tag == tag } ?: Language.SYSTEM
        }

    fun setLanguage(language: Language) {
        AppCompatDelegate.setApplicationLocales(
            if (language == Language.SYSTEM) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(language.tag),
        )
    }
}
