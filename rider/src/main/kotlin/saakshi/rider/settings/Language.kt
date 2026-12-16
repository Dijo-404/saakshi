package saakshi.rider.settings

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import saakshi.rider.Prefs
import java.util.Locale

object Language {
    fun set(activity: Activity, prefs: Prefs, tag: String) {
        prefs.language = tag
        if (Build.VERSION.SDK_INT >= 33) {
            activity.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
        } else {
            activity.recreate()
        }
    }

    fun wrap(base: Context): Context {
        val tag = Prefs(base).language
        if (Build.VERSION.SDK_INT >= 33 || tag.isEmpty()) return base
        val config = Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
        return base.createConfigurationContext(config)
    }
}
