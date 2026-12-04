package com.nuvio.app.core.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Text that state holders, controllers and repositories hand to the UI: a string resource with its
 * arguments, a plural, or raw text that is already final (a title, a user's own input).
 *
 * Keep visible text out of plain `String` state built in non-composable code: that is how English
 * slipped past translation. Logs and exception messages stay English, the UI shows a [UiText].
 */
@Immutable
sealed interface UiText {
    data class Resource(val res: StringResource, val args: List<Any> = emptyList()) : UiText
    data class Plural(val res: PluralStringResource, val count: Int, val args: List<Any> = listOf(count)) : UiText
    data class Raw(val text: String) : UiText

    companion object {
        val Empty: UiText = Raw("")
    }
}

fun uiText(res: StringResource, vararg args: Any): UiText = UiText.Resource(res, args.toList())

fun uiPlural(res: PluralStringResource, count: Int, vararg args: Any): UiText =
    UiText.Plural(res, count, if (args.isEmpty()) listOf(count) else args.toList())

fun uiRaw(text: String): UiText = UiText.Raw(text)

/** Resolves in composition. Inside lazy items prefer resolving in the page and passing the string. */
@Composable
fun UiText.resolve(): String = when (this) {
    is UiText.Resource -> stringResource(res, *resolvedArgs(args).toTypedArray())
    is UiText.Plural -> pluralStringResource(res, count, *resolvedArgs(args).toTypedArray())
    is UiText.Raw -> text
}

@Composable
private fun resolvedArgs(args: List<Any>): List<Any> = args.map { if (it is UiText) it.resolve() else it }

suspend fun UiText.load(): String = when (this) {
    is UiText.Resource -> getString(res, *args.map { if (it is UiText) it.load() else it }.toTypedArray())
    is UiText.Plural -> getPluralString(res, count, *args.map { if (it is UiText) it.load() else it }.toTypedArray())
    is UiText.Raw -> text
}

/**
 * Resolves off the composition, blocking, for code that must hand on a plain string (a Swing
 * callback, the player's JSON state). Never call it from composition.
 */
fun UiText.resolveBlocking(): String = runBlocking { load() }

/** [uiText] resolved right away, for non-composable code that stores a plain string. */
fun localizedString(res: StringResource, vararg args: Any): String = UiText.Resource(res, args.toList()).resolveBlocking()
