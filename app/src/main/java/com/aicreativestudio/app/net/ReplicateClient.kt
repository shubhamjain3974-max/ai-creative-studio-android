package com.aicreativestudio.app.net

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File

/**
 * Client for Replicate (https://replicate.com), used here to run a
 * video "character replace" model: given a reference video and a photo of
 * a character, it produces a new video with that character swapped in,
 * keeping the original motion, camera and background.
 *
 * Docs: https://replicate.com/docs/reference/api
 * Model used by default: https://replicate.com/wan-video/wan-2.2-animate-replace
 * (the exact version id lives in Settings / Prefs.DEFAULT_REPLICATE_VERSION —
 * Replicate periodically publishes newer versions of a model, so if this
 * stops working, grab the latest version id from that page).
 *
 * This client is intentionally generic (prediction create + poll + file
 * upload) so it keeps working even if the specific model's input field
 * names change — only the `input` JSON built in WebAppInterface would need
 * updating in that case.
 */
object ReplicateClient {

    private const val API_BASE = "https://api.replicate.com/v1"
    private val JSON_MEDIA = "application/json".toMediaType()

    /** Uploads a local file to Replicate's file store and returns a usable https URL. */
    fun uploadFile(token: String, file: File, mimeType: String): String {
        requireToken(token)
        val mediaType = mimeType.toMediaTypeOrNull() ?: "application/octet-stream".toMediaType()
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("content", file.name, file.asRequestBody(mediaType))
            .build()

        val request = Request.Builder()
            .url("$API_BASE/files")
            .addHeader("Authorization", "Bearer $token")
            .post(multipart)
            .build()

        HttpClient.client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ProviderException("Replicate file upload failed (HTTP ${response.code}): ${shorten(bodyStr)}")
            }
            val json = JSONObject(bodyStr)
            val url = json.optJSONObject("urls")?.optString("get")
                ?.takeIf { it.isNotBlank() }
                ?: json.optString("url").takeIf { it.isNotBlank() }
                ?: json.optString("serving_url").takeIf { it.isNotBlank() }
            return url ?: throw ProviderException(
                "Replicate accepted the file upload but didn't return a usable URL in its response. " +
                    "Check https://replicate.com/docs/reference/api for the current Files API response shape."
            )
        }
    }

    /**
     * Creates a prediction, polls until it finishes, and returns the final
     * prediction JSON (caller reads the "output" field).
     */
    fun runPrediction(
        token: String,
        version: String,
        input: JSONObject,
        maxWaitMillis: Long = 10 * 60 * 1000L,
        onProgress: ((String) -> Unit)? = null
    ): JSONObject {
        requireToken(token)
        val createBody = JSONObject().apply {
            put("version", version)
            put("input", input)
        }
        val createRequest = Request.Builder()
            .url("$API_BASE/predictions")
            .addHeader("Authorization", "Bearer $token")
            .post(createBody.toString().toRequestBody(JSON_MEDIA))
            .build()

        val created: JSONObject
        HttpClient.client.newCall(createRequest).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ProviderException("Replicate prediction failed to start (HTTP ${response.code}): ${shorten(bodyStr)}")
            }
            created = JSONObject(bodyStr)
        }

        val predictionId = created.optString("id").takeIf { it.isNotBlank() }
            ?: throw ProviderException("Replicate didn't return a prediction id.")

        val startTime = System.currentTimeMillis()
        var last = created
        while (true) {
            val status = last.optString("status")
            onProgress?.invoke(status)
            when (status) {
                "succeeded" -> return last
                "failed", "canceled" -> {
                    val err = last.optString("error", "no error message given")
                    throw ProviderException("Generation failed: $err")
                }
            }
            if (System.currentTimeMillis() - startTime > maxWaitMillis) {
                throw ProviderException("Generation timed out after waiting for a result. It may still finish on Replicate's dashboard.")
            }
            Thread.sleep(3000)

            val pollRequest = Request.Builder()
                .url("$API_BASE/predictions/$predictionId")
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
            HttpClient.client.newCall(pollRequest).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw ProviderException("Checking generation status failed (HTTP ${response.code}): ${shorten(bodyStr)}")
                }
                last = JSONObject(bodyStr)
            }
        }
    }

    /** Downloads the bytes of a Replicate output URL (some require the auth header, some don't; we send it either way). */
    fun downloadOutput(token: String, url: String): ByteArray {
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $token")
            .get()
            .build()
        HttpClient.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw ProviderException("Downloading the generated video failed (HTTP ${response.code}).")
            }
            return response.body?.bytes() ?: throw ProviderException("Downloaded an empty response for the generated video.")
        }
    }

    private fun requireToken(token: String) {
        if (token.isBlank()) {
            throw ProviderException("No Replicate API token set. Open Settings and paste your token from replicate.com/account/api-tokens.")
        }
    }

    private fun shorten(s: String, max: Int = 300): String =
        if (s.length <= max) s else s.substring(0, max) + "…"
}
