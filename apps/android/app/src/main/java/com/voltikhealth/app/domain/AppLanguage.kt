package com.voltikhealth.app.domain

/**
 * The language on screen, for the texts that are not Android resources: the example
 * data and the titles built from the API's numbers. The root composable sets it from
 * the locale of the resources in use, so both always speak the same language.
 */
object AppLanguage {
    @Volatile var english: Boolean = false
}

/** [pt] or [en], whichever language the app is showing now. */
fun tr(pt: String, en: String): String = if (AppLanguage.english) en else pt
