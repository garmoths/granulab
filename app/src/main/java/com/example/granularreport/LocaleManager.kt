package com.example.granularreport

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import java.util.Locale

/** Uygulama dil seçenekleri. Boş etiket = sistem varsayılanı. */
enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ENGLISH("en"),
    TURKISH("tr")
}

/**
 * Kullanıcının seçtiği dili kalıcı olarak saklar ve activity context'ine uygular.
 * API 24-35 arasında tek tip çalışır; seçim değişince activity yeniden oluşturulur.
 */
object LocaleManager {
    private const val PREFS = "app_settings"
    private const val KEY_LANG = "app_language_tag"

    fun getPersistedTag(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LANG, "") ?: ""

    fun persistTag(context: Context, tag: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANG, tag)
            .apply()
    }

    fun currentLanguage(context: Context): AppLanguage {
        val tag = getPersistedTag(context)
        return AppLanguage.values().firstOrNull { it.tag == tag } ?: AppLanguage.SYSTEM
    }

    /** Verilen context'i seçili dille sarmalar. Boş etiketse sistem dilini korur. */
    fun wrap(base: Context): Context {
        val tag = getPersistedTag(base)
        if (tag.isEmpty()) return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }
}

/** Compose LocalContext'ten en yakın Activity'yi bulur. */
fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}
