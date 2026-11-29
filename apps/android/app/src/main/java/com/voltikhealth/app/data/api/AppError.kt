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

internal fun httpError(status: Int, body: String?): AppError {
    if (status == 401) return AppError.SignedOut
    if (status == 404 && body.isNullOrBlank()) return AppError.NotFound
    val parsed = body?.let { runCatching { errorJson.decodeFromString(ErrorDto.serializer(), it) }.getOrNull() }
    return when {
        status >= 500 -> AppError.Server
        parsed == null -> if (status == 404) AppError.NotFound else AppError.Server
        status == 404 -> AppError.NotFound
        else -> AppError.Rejected(status, parsed.code, parsed.details.associate { it.field to it.issue })
    }
}
