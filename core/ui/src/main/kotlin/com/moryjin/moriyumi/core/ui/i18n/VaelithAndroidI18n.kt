package com.moryjin.moriyumi.core.ui.i18n

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.compose.runtime.staticCompositionLocalOf
import com.moryjin.moriyumi.core.model.VaelithI18n
import com.moryjin.moriyumi.core.model.VaelithLanguage
import java.util.Locale

val LocalVaelithLanguage = staticCompositionLocalOf { VaelithLanguage.ARABIC.tag }

/**
 * Android runtime binding for VaelithI18n backed directly by standard
 * res/values-<lang>/strings.xml resources compiled by AGP.
 */
object VaelithAndroidI18n {
    private const val PREFS_NAME = "vaelith_locale_prefs"
    private const val KEY_LANG = "app_language"

    private data class LocaleSnapshot(
        val tag: String,
        val resources: Resources,
    )

    @Volatile
    private var snapshot: LocaleSnapshot? = null

    private fun readAndroid13PerAppLocaleTag(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return runCatching {
            val lm = context.getSystemService(LocaleManager::class.java)
            val appLocales = lm?.applicationLocales
            if (appLocales != null && !appLocales.isEmpty) {
                val loc = appLocales[0]
                VaelithLanguage.resolveEffective(VaelithLanguage.SYSTEM.tag, loc).tag
            } else {
                null
            }
        }.getOrNull()
    }

    fun readSavedLanguageTag(context: Context): String {
        val sysPerApp = readAndroid13PerAppLocaleTag(context)
        if (!sysPerApp.isNullOrBlank()) return sysPerApp
        return runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LANG, VaelithLanguage.SYSTEM.tag)
                ?: VaelithLanguage.SYSTEM.tag
        }.getOrDefault(VaelithLanguage.SYSTEM.tag)
    }

    fun persistLanguageTagSync(context: Context, tag: String) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LANG, tag)
                .apply()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val lm = context.getSystemService(LocaleManager::class.java)
                val list = if (tag.equals(VaelithLanguage.SYSTEM.tag, ignoreCase = true)) {
                    LocaleList.getEmptyLocaleList()
                } else {
                    LocaleList.forLanguageTags(tag)
                }
                lm?.applicationLocales = list
            }
        }
    }

    fun localeFor(effective: VaelithLanguage): Locale = when (effective) {
        VaelithLanguage.CHINESE -> Locale.SIMPLIFIED_CHINESE
        VaelithLanguage.PORTUGUESE -> Locale.forLanguageTag("pt-BR")
        else -> Locale.forLanguageTag(effective.tag)
    }

    private fun resolveDeviceOrPerAppEffective(context: Context, settingTag: String): VaelithLanguage {
        val effectiveSetting = if (settingTag.equals(VaelithLanguage.SYSTEM.tag, ignoreCase = true) || settingTag.isBlank()) {
            readAndroid13PerAppLocaleTag(context) ?: VaelithLanguage.SYSTEM.tag
        } else {
            settingTag
        }
        val deviceLocale = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Resources.getSystem().configuration.locales[0]
        } else {
            @Suppress("DEPRECATION")
            Resources.getSystem().configuration.locale
        }
        return VaelithLanguage.resolveEffective(effectiveSetting, deviceLocale)
    }

    fun wrapContext(base: Context, settingTag: String = readSavedLanguageTag(base)): Context {
        val effective = resolveDeviceOrPerAppEffective(base, settingTag)
        val locale = localeFor(effective)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun applyLocale(context: Context, settingTag: String): VaelithLanguage {
        val effective = resolveDeviceOrPerAppEffective(context, settingTag)
        val snap = synchronized(this) {
            val cur = snapshot
            if (cur != null && cur.tag == effective.tag) {
                cur
            } else {
                val localizedCtx = wrapContext(context.applicationContext, effective.tag)
                val created = LocaleSnapshot(effective.tag, localizedCtx.resources)
                snapshot = created
                created
            }
        }
        val res = snap.resources
        VaelithI18n.activeLanguageTag = snap.tag
        VaelithI18n.resolver = { key ->
            val id = VaelithStringMap.lookupResId(key)
            if (id != 0) {
                runCatching { res.getString(id) }.getOrDefault(key)
            } else {
                key
            }
        }
        return effective
    }
}
