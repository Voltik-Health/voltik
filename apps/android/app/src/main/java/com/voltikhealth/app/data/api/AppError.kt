package com.voltikhealth.app.data.api

import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.time.format.DateTimeParseException

/**
 * Everything that can go wrong when talking to the API, in terms the screens can
 * act on. Patient-facing text never shows HTTP codes (components.md, ErrorState):
 * each screen turns these into a calm message.
 */
sealed class AppError(message: String? = null) : Exception(message) {
    /** No connection, timeout or DNS failure. */
    data object Offline : AppError("offline")
    /** The session token expired or was revoked: sign in again. */
    data object SignedOut : AppError("signed out")
    /** The server does not have this yet (an older API) or the item is gone. */
    data object NotFound : AppError("not found")
    /** The person does not share this with us, or no longer does. The API never says which. */
    data object NoAccess : AppError("no access")
    /** The API answered 4xx with a code from the contract, e.g. `email_in_use`. */
    data class Rejected(val status: Int, val code: String, val fields: Map<String, String> = emptyMap()) : AppError(code)
    /** 5xx or a body we could not read. */
    data object Server : AppError("server")
}

internal val errorJson = Json { ignoreUnknownKeys = true }

/** Runs an API call and turns its failures into [AppError]. */
suspend fun <T> apiCall(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: AppError) {
    Result.failure(e)
} catch (e: HttpException) {
    Result.failure(httpError(e.code(), e.response()?.errorBody()?.string()))
} catch (e: IOException) {
    Result.failure(AppError.Offline)
} catch (e: kotlinx.serialization.SerializationException) {
    Result.failure(AppError.Server)
} catch (e: DateTimeParseException) {
    Result.failure(AppError.Server)
}

/** The API says the same of a code that is wrong and of one already used, maybe by this phone in a try whose answer got lost. */
val Throwable.codeNotFound: Boolean get() = this is AppError.Rejected && code == "invite_not_found"

/** The 404s that answer a code the person typed, and not "the server does not have this". */
private val WRONG_CODES = setOf("invite_not_found", "code_not_found")

internal fun httpError(status: Int, body: String?): AppError {
    if (status == 401) return AppError.SignedOut
    if (status == 404 && body.isNullOrBlank()) return AppError.NotFound
    val parsed = body?.let { runCatching { errorJson.decodeFromString(ErrorDto.serializer(), it) }.getOrNull() }
    return when {
        // Not a failure that passes: this server does not have it.
        status == 503 && parsed?.code == "provider_unavailable" -> AppError.Rejected(status, parsed.code)
        status >= 500 -> AppError.Server
        parsed == null -> if (status == 404) AppError.NotFound else AppError.Server
        status == 404 && parsed.code !in WRONG_CODES -> AppError.NotFound
        else -> AppError.Rejected(status, parsed.code, parsed.details.associate { it.field to it.issue })
    }
}
