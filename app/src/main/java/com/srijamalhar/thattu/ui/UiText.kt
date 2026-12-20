package com.srijamalhar.thattu.ui

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

/**
 * Text a ViewModel hands to the screen without knowing the language. The screen turns it into
 * words with the current resources, so a status message follows the language switch like the rest
 * of the screen. Arguments may themselves be [UiText], for words inside a sentence.
 */
sealed interface UiText {
    data class Res(@StringRes val id: Int, val args: List<Any> = emptyList()) : UiText
    data class Plural(@PluralsRes val id: Int, val count: Int, val args: List<Any> = listOf(count)) : UiText

    /** Text that has no translation, such as an exception message from the system. */
    data class Raw(val text: String) : UiText

    fun resolve(resources: Resources): String {
        val resolvedArgs = when (this) {
            is Res -> args
            is Plural -> args
            is Raw -> emptyList()
        }.map { if (it is UiText) it.resolve(resources) else it }.toTypedArray()
        return when (this) {
            is Res -> resources.getString(id, *resolvedArgs)
            is Plural -> resources.getQuantityString(id, count, *resolvedArgs)
            is Raw -> text
        }
    }

    companion object {
        fun res(@StringRes id: Int, vararg args: Any): UiText = Res(id, args.toList())
        fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): UiText =
            Plural(id, count, if (args.isEmpty()) listOf(count) else args.toList())
    }
}

@Composable
fun UiText.asString(): String {
    LocalConfiguration.current // re-read when the language changes
    return resolve(LocalContext.current.resources)
}
