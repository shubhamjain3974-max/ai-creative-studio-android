package com.aicreativestudio.app

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Plain, programmatically-built settings screen (no XML layout, to match
 * the rest of this small starter app) where the user pastes their own API
 * keys. See README.md for where to get each one.
 */
class SettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val padding = dp(20)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
            setBackgroundColor(Color.parseColor("#0b1020"))
        }

        fun sectionTitle(text: String) = TextView(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            textSize = 18f
            setPadding(0, dp(18), 0, dp(6))
        }

        fun helpText(text: String) = TextView(this).apply {
            this.text = text
            setTextColor(Color.parseColor("#aab4ca"))
            textSize = 12f
            setPadding(0, 0, 0, dp(8))
        }

        fun fieldBox(hint: String, initial: String): EditText = EditText(this).apply {
            this.hint = hint
            setText(initial)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#6b7690"))
            setBackgroundColor(Color.parseColor("#151d31"))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        root.addView(TextView(this).apply {
            text = "Settings"
            setTextColor(Color.WHITE)
            textSize = 24f
            setPadding(0, 0, 0, dp(4))
        })
        root.addView(helpText("These are stored only on this phone, for your own personal use."))

        root.addView(sectionTitle("Image generation — Google Gemini"))
        root.addView(helpText(
            "Get a free key from Google AI Studio (aistudio.google.com) on your phone, then paste it here."
        ))
        val geminiField = fieldBox("Gemini API key", Prefs.getGeminiApiKey(this))
        root.addView(geminiField)

        root.addView(sectionTitle("Video generation — Replicate"))
        root.addView(helpText(
            "Create a free account at replicate.com from your phone, add billing (pay-per-use), " +
                "then copy an API token from replicate.com/account/api-tokens."
        ))
        val replicateTokenField = fieldBox("Replicate API token", Prefs.getReplicateToken(this))
        root.addView(replicateTokenField)

        root.addView(helpText(
            "Model version id (advanced — only change this if generation stops working; " +
                "get the latest from replicate.com/wan-video/wan-2.2-animate-replace):"
        ))
        val replicateVersionField = fieldBox("Replicate model version", Prefs.getReplicateVersion(this))
        root.addView(replicateVersionField)

        val saveButton = Button(this).apply {
            text = "Save"
            setPadding(0, dp(18), 0, 0)
        }
        root.addView(saveButton)

        val backButton = Button(this).apply {
            text = "Back"
            setPadding(0, dp(8), 0, 0)
        }
        root.addView(backButton)

        saveButton.setOnClickListener {
            Prefs.setGeminiApiKey(this, geminiField.text.toString())
            Prefs.setReplicateToken(this, replicateTokenField.text.toString())
            Prefs.setReplicateVersion(this, replicateVersionField.text.toString())
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
        }
        backButton.setOnClickListener { finish() }

        val scroll = ScrollView(this).apply {
            addView(root)
            setBackgroundColor(Color.parseColor("#0b1020"))
        }
        setContentView(scroll)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
