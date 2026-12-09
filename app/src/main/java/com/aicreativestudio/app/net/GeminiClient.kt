package com.aicreativestudio.app.net

import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Client for Google's Gemini image generation/editing model (marketed as
 * "Nano Banana") via the Interactions API.
 *
 * Docs: https://ai.google.dev/gemini-api/docs/image-generation
 *
 * This endpoint and its JSON shape are current as of when this app was
 * built (December 2026). Google updates its AI APIs fairly often — if this
 * stops working, check the docs link above and compare the request/response
 * shape used here (search this file for "interactions").
 */
object GeminiClient {

    private const val ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/interactions"
    private const val MODEL = "gemini-nano-banana-2.1"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    data class ImageInput(val bytes: ByteArray, val mimeType: String)
    data class ImageResult(val bytes: ByteArray, val mimeType: String)

    /**
     * Sends one text prompt plus one or more reference images and returns the
     * single generated image.
     */
    fun generateImage(apiKey: String, prompt: String, images: List<ImageInput>): ImageResult {
        if (apiKey.isBlank()) {
            throw ProviderException("No Gemini API key set. Open Settings and paste your key from Google AI Studio.")
        }
        if (images.isEmpty()) {
            throw ProviderException("No input images provided.")
        }

        val inputArray = JSONArray()
        inputArray.put(JSONObject().apply {
            put("type", "text")
            put("text", prompt)
        })
        for (img in images) {
            inputArray.put(JSONObject().apply {
                put("type", "image")
                put("mime_type", img.mimeType)
                put("data", Base64.encodeToString(img.bytes, Base64.NO_WRAP))
            })
        }

        val body = JSONObject().apply {
            put("model", MODEL)
            put("input", inputArray)
            put("response_format", JSONObject().apply {
                put("type", "image")
                put("mime_type", "image/png")
            })
        }

        val request = Request.Builder()
            .url(ENDPOINT)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()

        HttpClient.client.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ProviderException(
                    "Gemini request failed (HTTP ${response.code}): ${shorten(responseBody)}"
                )
            }
            return extractImage(responseBody)
        }
    }

    private fun extractImage(rawJson: String): ImageResult {
        val json = try {
            JSONObject(rawJson)
        } catch (e: Exception) {
            throw ProviderException("Gemini returned a response that wasn't valid JSON.", e)
        }

        // Preferred shape: a top-level "output_image" object with base64 "data".
        json.optJSONObject("output_image")?.let { outputImage ->
            val data = outputImage.optString("data", "")
            if (data.isNotEmpty()) {
                val mime = outputImage.optString("mime_type", "image/png")
                return ImageResult(Base64.decode(data, Base64.DEFAULT), mime)
            }
        }

        // Fallback shape: scan steps[].content[] (or content_block[]) for an
        // item with type == "image" and a "data" field.
        val steps = json.optJSONArray("steps")
        if (steps != null) {
            for (i in 0 until steps.length()) {
                val step = steps.optJSONObject(i) ?: continue
                val content = step.optJSONArray("content") ?: step.optJSONArray("content_block")
                if (content != null) {
                    for (j in 0 until content.length()) {
                        val block = content.optJSONObject(j) ?: continue
                        if (block.optString("type") == "image") {
                            val data = block.optString("data", "")
                            if (data.isNotEmpty()) {
                                val mime = block.optString("mime_type", "image/png")
                                return ImageResult(Base64.decode(data, Base64.DEFAULT), mime)
                            }
                        }
                    }
                }
            }
        }

        throw ProviderException(
            "Gemini responded successfully, but no image data was found in the response. " +
                "The API's response shape may have changed; check https://ai.google.dev/gemini-api/docs/image-generation"
        )
    }

    private fun shorten(s: String, max: Int = 300): String =
        if (s.length <= max) s else s.substring(0, max) + "…"
}
