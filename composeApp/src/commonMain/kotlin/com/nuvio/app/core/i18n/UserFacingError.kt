package com.nuvio.app.core.i18n

import co.touchlab.kermit.Logger

/**
 * An exception whose message is already localized text meant for the user, for example
 * `throw UserFacingException(getString(Res.string.library_server_title_unsupported))`.
 * Any other exception message is English for logs and is never shown: see [userMessage].
 */
open class UserFacingException(message: String) : IllegalStateException(message), UserFacing

/** [UserFacingException] for code that callers catch as [IllegalArgumentException], such as input checks. */
class UserFacingArgumentException(message: String) : IllegalArgumentException(message), UserFacing

/** Marks an exception whose message is localized text for the screen. */
interface UserFacing

private val log = Logger.withTag("UserMessage")

/**
 * The text to show for this error: the message of a [UserFacingException], otherwise `null`, so
 * callers write `error.userMessage() ?: getString(Res.string.<feature>_failed)`. The English
 * message of any other exception goes to the log instead of the screen.
 */
fun Throwable.userMessage(): String? {
    if (this is UserFacing) return message
    log.d { "Showing a localized fallback instead of: ${this::class.simpleName}: $message" }
    return null
}

/** Like Kotlin's `error()`, for a message that is already localized and should reach the screen. */
fun userError(localizedMessage: String): Nothing = throw UserFacingException(localizedMessage)

/** Like Kotlin's `require()` failing, for a localized message: throws [UserFacingArgumentException]. */
fun userArgumentError(localizedMessage: String): Nothing = throw UserFacingArgumentException(localizedMessage)
