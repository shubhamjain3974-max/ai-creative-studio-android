package com.aicreativestudio.app

import android.content.Context

/**
 * Very small wrapper around SharedPreferences for the handful of settings
 * this app needs: the user's own API keys/tokens for the AI providers.
 *
 * NOTE: This app is designed for a single person's own personal use (one
 * device, one user). The keys are stored in this app's private storage
 * (not readable by other apps on a non-rooted device), but they are not
 * encrypted at rest. That is an acceptable trade-off for a personal tool
 * you run yourself. If this app is ever turned into something you publish
 * for other people to install, API keys must move to a server you control
 * instead of living on each person's phone (see OWNER_AND_PAYMENTS.md).
 */
object Prefs {
    private const val FILE = "studio_prefs"
    private const val KEY_GEMINI_API_KEY = "gemini_api_key"
    private const val KEY_REPLICATE_TOKEN = "replicate_token"
    private const val KEY_REPLICATE_VERSION = "replicate_version"

    // A specific, known-good version of the "wan-2.2-animate-replace" model on
    // Replicate at the time this app was built. Model versions on Replicate
    // are periodically superseded; if generation stops working, check
    // https://replicate.com/wan-video/wan-2.2-animate-replace for the latest
    // version id and paste it into Settings.
    const val DEFAULT_REPLICATE_VERSION =
        "33ec6b986ba9010eee4cd812be67d25e72150fad7d2b11d3abed66a9c7ac1ba1"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun getGeminiApiKey(context: Context): String =
        prefs(context).getString(KEY_GEMINI_API_KEY, "") ?: ""

    fun setGeminiApiKey(context: Context, value: String) {
        prefs(context).edit().putString(KEY_GEMINI_API_KEY, value.trim()).apply()
    }

    fun getReplicateToken(context: Context): String =
        prefs(context).getString(KEY_REPLICATE_TOKEN, "") ?: ""

    fun setReplicateToken(context: Context, value: String) {
        prefs(context).edit().putString(KEY_REPLICATE_TOKEN, value.trim()).apply()
    }

    fun getReplicateVersion(context: Context): String =
        prefs(context).getString(KEY_REPLICATE_VERSION, DEFAULT_REPLICATE_VERSION)
            ?: DEFAULT_REPLICATE_VERSION

    fun setReplicateVersion(context: Context, value: String) {
        val v = value.trim()
        prefs(context).edit()
            .putString(KEY_REPLICATE_VERSION, if (v.isEmpty()) DEFAULT_REPLICATE_VERSION else v)
            .apply()
    }

    fun hasGeminiKey(context: Context): Boolean = getGeminiApiKey(context).isNotBlank()
    fun hasReplicateToken(context: Context): Boolean = getReplicateToken(context).isNotBlank()
}
