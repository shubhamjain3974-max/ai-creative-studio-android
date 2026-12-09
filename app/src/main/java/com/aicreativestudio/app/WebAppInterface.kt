package com.aicreativestudio.app

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import com.aicreativestudio.app.net.GeminiClient
import com.aicreativestudio.app.net.ProviderException
import com.aicreativestudio.app.net.ReplicateClient
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

class WebAppInterface(private val activity: MainActivity, private val webView: WebView) {

    private val pool = Executors.newCachedThreadPool()
    private val tag = "AICreativeStudio"

    @JavascriptInterface
    fun hasKeys(): String {
        val json = JSONObject()
        json.put("gemini", Prefs.hasGeminiKey(activity))
        json.put("replicate", Prefs.hasReplicateToken(activity))
        return json.toString()
    }

    @JavascriptInterface
    fun openSettings() {
        activity.runOnUiThread {
            activity.startActivity(Intent(activity, SettingsActivity::class.java))
        }
    }

    @JavascriptInterface
    fun submitImageJob(
        requestId: String,
        targetB64: String,
        targetMime: String,
        characterB64: String,
        characterMime: String,
        prompt: String,
        consent: Boolean
    ) {
        pool.execute {
            try {
                if (!consent) {
                    throw ProviderException("Please confirm you own these images or have consent to use them.")
                }
                notifyProgress(requestId, "Preparing images…")
                val targetJpeg = ImageUtils.normalizeToJpeg(decodeB64(targetB64))
                val characterJpeg = ImageUtils.normalizeToJpeg(decodeB64(characterB64))

                val apiKey = Prefs.getGeminiApiKey(activity)
                notifyProgress(requestId, "Generating image with Gemini…")
                val result = GeminiClient.generateImage(
                    apiKey,
                    buildImagePrompt(prompt),
                    listOf(
                        GeminiClient.ImageInput(targetJpeg, "image/jpeg"),
                        GeminiClient.ImageInput(characterJpeg, "image/jpeg")
                    )
                )

                val saved = MediaStoreSaver.saveImage(
                    activity, result.bytes, "ai_creative_studio_${System.currentTimeMillis()}.jpg"
                )
                val dataUri = "data:${result.mimeType};base64," +
                    Base64.encodeToString(result.bytes, Base64.NO_WRAP)
                notifyResult(requestId, "image_result", dataUri)
                notifySavedBanner(saved.inPublicGallery)
            } catch (e: Exception) {
                Log.e(tag, "Image job failed", e)
                notifyResult(requestId, "error", friendlyMessage(e))
            }
        }
    }

    @JavascriptInterface
    fun submitVideoJob(
        requestId: String,
        videoB64: String,
        videoMime: String,
        characterB64: String,
        characterMime: String,
        prompt: String,
        format: String,
        consent: Boolean
    ) {
        pool.execute {
            try {
                if (!consent) {
                    throw ProviderException("Please confirm you own this video/image or have consent to use them.")
                }
                val token = Prefs.getReplicateToken(activity)
                val version = Prefs.getReplicateVersion(activity)

                notifyProgress(requestId, "Preparing files…")
                val videoBytes = decodeB64(videoB64)
                val characterJpeg = ImageUtils.normalizeToJpeg(decodeB64(characterB64))

                val videoFile = File.createTempFile("ref_video", extensionFor(videoMime), activity.cacheDir)
                videoFile.writeBytes(videoBytes)
                val charFile = File.createTempFile("character", ".jpg", activity.cacheDir)
                charFile.writeBytes(characterJpeg)

                notifyProgress(requestId, "Uploading reference video…")
                val videoUrl = ReplicateClient.uploadFile(token, videoFile, videoMime.ifBlank { "video/mp4" })
                notifyProgress(requestId, "Uploading character image…")
                val charUrl = ReplicateClient.uploadFile(token, charFile, "image/jpeg")

                videoFile.delete()
                charFile.delete()

                // Note: this model keeps the reference video's own framing/aspect
                // ratio — there is no separate output-format input to set here.
                val input = JSONObject().apply {
                    put("video", videoUrl)
                    put("character_image", charUrl)
                    put("resolution", 720)
                    put("merge_audio", true)
                }

                notifyProgress(requestId, "Generating video… this can take a few minutes")
                val prediction = ReplicateClient.runPrediction(token, version, input) { status ->
                    notifyProgress(requestId, "Generating video… ($status)")
                }

                val outputUrl = extractOutputUrl(prediction)
                    ?: throw ProviderException("Generation finished but no output video URL was returned.")

                notifyProgress(requestId, "Downloading result…")
                val videoBytesOut = ReplicateClient.downloadOutput(token, outputUrl)
                val saved = MediaStoreSaver.saveVideo(
                    activity, videoBytesOut, "ai_creative_studio_${System.currentTimeMillis()}.mp4"
                )

                notifyResult(requestId, "video_result", saved.uri.toString())
                notifySavedBanner(saved.inPublicGallery)
                offerToPlayOrShare(saved.uri)
            } catch (e: Exception) {
                Log.e(tag, "Video job failed", e)
                notifyResult(requestId, "error", friendlyMessage(e))
            }
        }
    }

    // ---- helpers ----

    private fun buildImagePrompt(userPrompt: String): String {
        val base = "Combine these two reference images into one new photorealistic image: " +
            "take the person's facial identity and likeness from the second image, and the pose, outfit, " +
            "background, lighting and composition from the first image."
        return if (userPrompt.isBlank()) base else "$base Additional instructions: $userPrompt"
    }

    private fun extractOutputUrl(prediction: JSONObject): String? {
        val output = prediction.opt("output") ?: return null
        return when (output) {
            is String -> output
            is org.json.JSONArray -> if (output.length() > 0) output.optString(0) else null
            else -> null
        }
    }

    private fun decodeB64(raw: String): ByteArray {
        val marker = "base64,"
        val idx = raw.indexOf(marker)
        val clean = if (idx >= 0) raw.substring(idx + marker.length) else raw
        return Base64.decode(clean, Base64.DEFAULT)
    }

    private fun extensionFor(mime: String): String = when {
        mime.contains("quicktime") || mime.contains("mov") -> ".mov"
        mime.contains("webm") -> ".webm"
        else -> ".mp4"
    }

    private fun friendlyMessage(e: Exception): String =
        if (e is ProviderException) (e.message ?: "Unknown error") else "Something went wrong: ${e.message}"

    private fun notifyProgress(requestId: String, message: String) =
        callJs("progress", requestId, message)

    private fun notifyResult(requestId: String, type: String, payload: String) =
        callJs(type, requestId, payload)

    private fun callJs(type: String, requestId: String, payload: String) {
        val js = "window.onJobUpdate && window.onJobUpdate(" +
            "${JSONObject.quote(requestId)}, ${JSONObject.quote(type)}, ${JSONObject.quote(payload)});"
        activity.runOnUiThread { webView.evaluateJavascript(js, null) }
    }

    private fun notifySavedBanner(inPublicGallery: Boolean) {
        val js = "window.onSaved && window.onSaved(${inPublicGallery});"
        activity.runOnUiThread { webView.evaluateJavascript(js, null) }
    }

    private fun offerToPlayOrShare(uri: Uri) {
        activity.runOnUiThread {
            AlertDialog.Builder(activity)
                .setTitle("Video ready")
                .setMessage("Your generated video has been saved. What would you like to do?")
                .setPositiveButton("Play") { _, _ ->
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "video/mp4")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    activity.startActivity(intent)
                }
                .setNeutralButton("Share") { _, _ ->
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "video/mp4"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    activity.startActivity(Intent.createChooser(intent, "Share video"))
                }
                .setNegativeButton("Close", null)
                .show()
        }
    }
}
