package com.srijamalhar.thattu.i18n

import com.srijamalhar.thattu.ui.locale.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppLanguageTest {

    @Test
    fun readsRegionalTags() {
        assertEquals(AppLanguage.KANNADA, AppLanguage.fromTag("kn-IN"))
        assertEquals(AppLanguage.HINDI, AppLanguage.fromTag("hi"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en-GB"))
        assertEquals(AppLanguage.KANNADA, AppLanguage.fromTag(" kn "))
    }

    @Test
    fun unsupportedOrMissingTagsGiveNull() {
        assertNull(AppLanguage.fromTag("ta-IN"))
        assertNull(AppLanguage.fromTag(""))
        assertNull(AppLanguage.fromTag(null))
    }

    @Test
    fun theUsersPickWinsOverThePhone() {
        assertEquals(AppLanguage.HINDI, AppLanguage.resolve("hi", listOf("kn-IN", "en-IN")))
    }

    @Test
    fun withoutAPickTheFirstSupportedPhoneLanguageWins() {
        // A Tamil-first phone that also lists Kannada gets Kannada, not English.
        assertEquals(AppLanguage.KANNADA, AppLanguage.resolve(null, listOf("ta-IN", "kn-IN", "en-IN")))
        assertEquals(AppLanguage.HINDI, AppLanguage.resolve("xx", listOf("hi-IN")))
    }

    @Test
    fun englishWhenNothingMatches() {
        assertEquals(AppLanguage.ENGLISH, AppLanguage.resolve(null, listOf("fr-FR", "ta-IN")))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.resolve(null, emptyList()))
    }
}
