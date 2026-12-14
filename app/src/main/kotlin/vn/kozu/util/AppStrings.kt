package vn.kozu.util

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.util.Locale

object AppStrings {
    @Volatile private var base: Context? = null

    @Volatile private var cachedTag: String? = null

    @Volatile private var cachedContext: Context? = null

    fun init(context: Context) {
        base = context.applicationContext
    }

    fun get(
        @StringRes id: Int,
        vararg args: Any,
    ): String = localized().getString(id, *args)

    fun plural(
        @PluralsRes id: Int,
        quantity: Int,
        vararg args: Any,
    ): String = localized().resources.getQuantityString(id, quantity, *args)

    @Volatile private var englishContext: Context? = null

    fun english(
        @StringRes id: Int,
    ): String {
        val cached = englishContext
        if (cached != null) return cached.getString(id)
        val context = checkNotNull(base) { "AppStrings.init must run before strings are requested" }
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(Locale.ENGLISH)
        return context
            .createConfigurationContext(configuration)
            .also { englishContext = it }
            .getString(id)
    }

    private fun localized(): Context {
        val context = checkNotNull(base) { "AppStrings.init must run before strings are requested" }
        val tag = AppLocaleManager.currentLanguageTag(context)
        val cached = cachedContext
        if (cached != null && tag == cachedTag) return cached
        return AppLocaleManager.wrapContext(context).also {
            cachedContext = it
            cachedTag = tag
        }
    }
}
