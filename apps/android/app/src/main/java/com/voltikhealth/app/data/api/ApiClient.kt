package com.voltikhealth.app.data.api

import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/** JSON settings shared by the app: tolerant to new fields, leaves out nulls we don't set. */
val ApiJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
}

/**
 * Adds `Authorization: Bearer <token>` to every request, and calls
 * [onUnauthorized] when the API answers 401 so the app can go back to sign-in.
 */
class AuthInterceptor(
    private val token: () -> String?,
    private val onUnauthorized: () -> Unit,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val request = token()?.let { original.newBuilder().header("Authorization", "Bearer $it").build() } ?: original
        val response = chain.proceed(request)
        // A 401 from a sign-in endpoint is a bad provider token, not an expired session.
        if (response.code == 401 && !original.url.encodedPath.contains("/v1/auth/")) onUnauthorized()
        return response
    }
}

object ApiClient {
    fun create(
        baseUrl: String,
        token: () -> String?,
        onUnauthorized: () -> Unit,
        userAgent: String,
    ): VoltikApi {
        val http = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", userAgent)
                        .header("Accept", "application/json")
                        .build(),
                )
            }
            .addInterceptor(AuthInterceptor(token, onUnauthorized))
            .build()
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(http)
            .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(VoltikApi::class.java)
    }
}
