package com.srijamalhar.thattu.ui.locale

import java.util.Locale

/**
 * The languages the app is translated into. Pure Kotlin, so the choice logic is unit tested
 * on the JVM; [AppLocales] does the Android side.
 */
enum class AppLanguage(val tag: String) {
    ENGLISH("en"),
    KANNADA("kn"),
    HINDI("hi"),
    ;

    companion object {
        /** The supported language for a BCP 47 tag such as "kn-IN", or null if we don't have it. */
        fun fromTag(tag: String?): AppLanguage? {
            if (tag.isNullOrBlank()) return null
            val language = Locale.forLanguageTag(tag.trim()).language
            return entries.firstOrNull { it.tag == language }
        }

        /**
         * What the app shows: the user's own pick if they made one, else the first of the phone's
         * languages that we support, else English. A Kannada speaker whose phone is set to
         * "Kannada, then English" gets Kannada without touching the switch.
         */
        fun resolve(chosen: String?, systemTags: List<String>): AppLanguage =
            fromTag(chosen) ?: systemTags.firstNotNullOfOrNull { fromTag(it) } ?: ENGLISH
    }
}
