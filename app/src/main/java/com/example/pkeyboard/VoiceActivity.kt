package com.example.pkeyboard

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast

/** پل بین صفحه‌ی گفتار و کیبورد (هر دو در یک پروسه‌اند). */
object VoiceBridge {
    @Volatile
    var pending: String? = null

    @Volatile
    var listener: (() -> Unit)? = null

    fun deliver(text: String) {
        pending = text
        listener?.invoke()
    }
}

/** صفحه‌ی شفاف که تشخیص گفتار گوگل را باز می‌کند و متن را به کیبورد می‌دهد. */
class VoiceActivity : Activity() {

    private val requestCode = 77

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val lang = intent.getStringExtra("lang") ?: "fa-IR"
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, if (lang.startsWith("fa")) "بگو..." else "Speak")
        try {
            startActivityForResult(i, requestCode)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "سرویس تشخیص گفتار گوگل روی این گوشی نیست", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode == RESULT_OK) {
            val text = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!text.isNullOrBlank()) VoiceBridge.deliver(text)
        }
        finish()
    }
}
