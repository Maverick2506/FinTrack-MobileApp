package com.example.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Manages the OkHttp + Retrofit client for Fintrack-backend with:
 * - 60-second timeouts (Render free-tier cold start resilience)
 * - Automatic `Authorization: Bearer <token>` injection (never logged)
 * - Automatic 401 session-expired callback
 * - Dynamic HTTPS base URL rebuilding when the user changes their backend server
 */
class FinTrackRemoteClient(
    private val authStore: SecureAuthStore,
    private val onSessionExpired: () -> Unit
) {

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val original = chain.request()
            val isLoginRequest = original.url.encodedPath.endsWith("/auth/login")
            val sentToken = if (!isLoginRequest) authStore.getToken()?.takeIf { it.isNotBlank() } else null
            val reqBuilder = original.newBuilder()
            if (original.header("Accept") == null) {
                reqBuilder.header("Accept", "application/json")
            }
            if (sentToken != null) {
                reqBuilder.header("Authorization", "Bearer $sentToken")
            }
            val response = chain.proceed(reqBuilder.build())
            if (response.code == 401 && sentToken != null && !isLoginRequest) {
                if (authStore.clearTokenIfMatches(sentToken)) {
                    onSessionExpired()
                }
            }
            response
        }
        .build()

    @Volatile
    private var cachedBaseUrl: String? = null

    @Volatile
    private var cachedService: FinTrackApiService? = null

    fun service(): FinTrackApiService {
        val currentUrl = authStore.getBaseUrl()
        val existing = cachedService
        if (existing != null && cachedBaseUrl == currentUrl) {
            return existing
        }
        synchronized(this) {
            val recheck = cachedService
            if (recheck != null && cachedBaseUrl == currentUrl) {
                return recheck
            }
            val retrofit = Retrofit.Builder()
                .baseUrl(currentUrl)
                .client(okHttpClient)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
            val created = retrofit.create(FinTrackApiService::class.java)
            cachedBaseUrl = currentUrl
            cachedService = created
            return created
        }
    }

    fun formatError(throwable: Throwable): String {
        if (throwable is CancellationException) return ""
        return when (throwable) {
            is HttpException -> {
                val rawBody = runCatching { throwable.response()?.errorBody()?.string() }.getOrNull()
                val parsed = rawBody?.let {
                    runCatching { json.decodeFromString<ApiErrorResponse>(it) }.getOrNull()
                }
                val serverMsg = parsed?.error?.takeIf { it.isNotBlank() }
                    ?: parsed?.message?.takeIf { it.isNotBlank() }
                serverMsg ?: when (throwable.code()) {
                    401 -> "Session expired or invalid password. Please sign in again."
                    403 -> "Access denied by server."
                    404 -> "Item not found on server."
                    429 -> "Too many requests. Please wait a moment and try again."
                    503 -> "Service temporarily unavailable on server."
                    else -> "Server error (${throwable.code()})."
                }
            }
            is IOException -> "Couldn't reach the FinTrack server. Render free instances can take 30–60s to wake up—try again."
            else -> throwable.message ?: "Unexpected network error."
        }
    }
}
