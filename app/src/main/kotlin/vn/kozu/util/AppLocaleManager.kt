package vn.kozu.util

import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import vn.kozu.domain.model.AppLanguage

object AppLocaleManager {
    private const val PREFERENCES_NAME = "app_locale_preferences"
    private const val KEY_LANGUAGE_TAG = "app_language_tag"
    private const val KEY_PLATFORM_LOCALE_MIGRATED = "platform_locale_migrated"
    private const val SWITCH_FADE_IN_MS = 140L
    private const val SWITCH_HOLD_MS = 480L

    private val revisionState = MutableStateFlow(0)
    val revision: StateFlow<Int> = revisionState.asStateFlow()

    fun currentLanguageTag(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manager = context.getSystemService(android.app.LocaleManager::class.java)
            if (manager != null) {
                migrateLegacyPreference(context, manager)
                val platformTag = manager.applicationLocales.toLanguageTags().substringBefore(',')
                val normalized = AppLanguage.normalize(platformTag)

                if (platformTag.isNotBlank() && normalized.isBlank()) {
                    manager.applicationLocales = LocaleList.getEmptyLocaleList()
                }
                return normalized
            }
            return AppLanguage.SYSTEM.tag
        }

        return AppLanguage.normalize(
            context
                .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LANGUAGE_TAG, AppLanguage.SYSTEM.tag),
        )
    }

    private val switchingState = MutableStateFlow(false)
    val switching: StateFlow<Boolean> = switchingState.asStateFlow()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun applyLanguage(
        context: Context,
        languageTag: String,
    ) {
        val appContext = context.applicationContext
        scope.launch {
            switchingState.value = true
            delay(SWITCH_FADE_IN_MS)
            applyNow(appContext, languageTag)
            delay(SWITCH_HOLD_MS)
            switchingState.value = false
        }
    }

    private fun applyNow(
        context: Context,
        languageTag: String,
    ) {
        val normalized = AppLanguage.normalize(languageTag)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manager = context.getSystemService(android.app.LocaleManager::class.java) ?: return
            manager.applicationLocales =
                if (normalized.isBlank()) {
                    LocaleList.getEmptyLocaleList()
                } else {
                    LocaleList.forLanguageTags(normalized)
                }
            context
                .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_PLATFORM_LOCALE_MIGRATED, true)
                .apply()
            revisionState.value += 1
            return
        }

        context
            .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE_TAG, normalized)
            .apply()
        Locale.setDefault(
            if (normalized.isBlank()) {
                Resources.getSystem().configuration.locales.get(0)
            } else {
                Locale.forLanguageTag(normalized)
            },
        )
        revisionState.value += 1
    }

    fun localizedContext(base: Context): Context {
        val tag = currentLanguageTag(base)
        val configuration = Configuration(base.resources.configuration)
        if (tag.isBlank()) {
            configuration.setLocales(Resources.getSystem().configuration.locales)
        } else {
            val locale = Locale.forLanguageTag(tag)
            configuration.setLocale(locale)
            configuration.setLayoutDirection(locale)
        }
        val resources = base.createConfigurationContext(configuration).resources
        return object : ContextWrapper(base) {
            override fun getResources(): Resources = resources
        }
    }

    private fun migrateLegacyPreference(
        context: Context,
        manager: android.app.LocaleManager,
    ) {
        val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        if (preferences.getBoolean(KEY_PLATFORM_LOCALE_MIGRATED, false)) return

        val legacyTag =
            AppLanguage.normalize(preferences.getString(KEY_LANGUAGE_TAG, AppLanguage.SYSTEM.tag))
        if (manager.applicationLocales.isEmpty && legacyTag.isNotBlank()) {
            manager.applicationLocales = LocaleList.forLanguageTags(legacyTag)
        }
        preferences.edit().putBoolean(KEY_PLATFORM_LOCALE_MIGRATED, true).apply()
    }

    fun wrapContext(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base

        val languageTag = currentLanguageTag(base)
        if (languageTag.isBlank()) {
            val systemLocale = base.resources.configuration.locales.get(0)
            if (systemLocale != null) Locale.setDefault(systemLocale)
            return base
        }

        val locale = Locale.forLanguageTag(languageTag)
        Locale.setDefault(locale)
        val configuration =
            Configuration(base.resources.configuration).apply {
                setLocale(locale)
                setLayoutDirection(locale)
            }
        return base.createConfigurationContext(configuration)
    }
}
