package com.aicreativestudio.app.net

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Shared OkHttp client used by both provider clients. */
object HttpClient {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.MINUTES)
        .build()
}

/** Thrown for any provider/network failure, with a message safe to show in the UI. */
class ProviderException(message: String, cause: Throwable? = null) : Exception(message, cause)
