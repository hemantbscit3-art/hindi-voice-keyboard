package com.example.hindivoicekeyboard

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.TextView
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.common.model.DownloadConditions

/**
 * Keyboard that listens to Hindi speech and types English text.
 * Flow: SpeechRecognizer (hi-IN) -> ML Kit translate (hi -> en) -> commitText.
 */
class VoiceTranslateIME : InputMethodService() {

    private var recognizer: SpeechRecognizer? = null
    private var translator: Translator? = null
    private var statusView: TextView? = null
    private var micButton: Button? = null
    private var listening = false
    private var modelReady = false
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.HINDI)
            .setTargetLanguage(TranslateLanguage.ENGLISH)
            .build()
        translator = Translation.getClient(options).also { t ->
            t.downloadModelIfNeeded(DownloadConditions.Builder().build())
                .addOnSuccessListener { modelReady = true }
                .addOnFailureListener {
                    setStatus("Translation model download nahi hua. Internet check karein.")
                }
        }
    }

    override fun onCreateInputView(): View {
        val view = layoutInflater.inflate(R.layout.keyboard_view, null)
        statusView = view.findViewById(R.id.status)
        micButton = view.findViewById(R.id.mic)

        micButton?.setOnClickListener {
            if (listening) stopListening() else startListening()
        }
        view.findViewById<Button>(R.id.space).setOnClickListener {
            currentInputConnection?.commitText(" ", 1)
        }
        view.findViewById<Button>(R.id.backspace).setOnClickListener {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        }
        view.findViewById<Button>(R.id.enter).setOnClickListener {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
        view.findViewById<Button>(R.id.switch_kb).setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }
        return view
    }

    private fun startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            setStatus("Mic permission chahiye. App kholkar Allow karein.")
            startActivity(
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            setStatus("Is phone par speech recognition available nahi hai.")
            return
        }

        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(listener)
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        recognizer?.startListening(intent)
        listening = true
        micButton?.text = "⏹  Sun raha hoon... (rokne ke liye dabayein)"
    }

    private fun stopListening() {
        recognizer?.stopListening()
        resetMic()
    }

    private fun resetMic() {
        listening = false
        micButton?.text = "🎤  Hindi bolo"
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = setStatus("Boliye...")
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() { resetMic() }
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            if (!text.isNullOrBlank()) setStatus(text)
        }

        override fun onResults(results: Bundle?) {
            resetMic()
            val hindi = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            if (hindi.isNullOrBlank()) {
                setStatus("Kuch sunai nahi diya. Dobara try karein.")
                return
            }
            translateAndType(hindi)
        }

        override fun onError(error: Int) {
            resetMic()
            setStatus(
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Kuch sunai nahi diya. Dobara boliye."
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network problem. Internet check karein."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mic permission chahiye."
                    else -> "Error ($error). Dobara try karein."
                }
            )
        }
    }

    private fun translateAndType(hindi: String) {
        setStatus("Translate ho raha hai...")
        Thread {
            val apiKey = getSharedPreferences("settings", MODE_PRIVATE)
                .getString("api_key", "").orEmpty().trim()
            var online: String? = null
            if (apiKey.isNotEmpty()) {
                online = try { translateWithClaude(hindi, apiKey) } catch (e: Exception) { null }
            }
            if (online.isNullOrBlank()) {
                online = try { translateOnline(hindi) } catch (e: Exception) { null }
            }
            handler.post {
                if (!online.isNullOrBlank()) {
                    typeResult(online, hindi)
                } else {
                    translateOffline(hindi)
                }
            }
        }.start()
    }

    /** Claude: natural, grammatically correct English (also fixes speech-recognition slips). */
    private fun translateWithClaude(hindi: String, apiKey: String): String? {
        val system = "The user dictated the following text by voice in Hindi (it may be mixed with " +
            "English words and may contain speech-recognition mistakes). Write what they meant as " +
            "natural, grammatically correct English, keeping the meaning and tone. " +
            "Reply with ONLY the English text: no quotes, no notes, no explanation."
        val payload = JSONObject()
            .put("model", "claude-haiku-5-5")
            .put("max_tokens", 400)
            .put("system", system)
            .put(
                "messages",
                JSONArray().put(JSONObject().put("role", "user").put("content", hindi))
            )
        val conn = URL("https://api.anthropic.com/v1/messages")
            .openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 8000
        conn.readTimeout = 20000
        conn.doOutput = true
        conn.setRequestProperty("content-type", "application/json")
        conn.setRequestProperty("x-api-key", apiKey)
        conn.setRequestProperty("anthropic-version", "2023-06-01")
        return try {
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            JSONObject(body).getJSONArray("content").getJSONObject(0).getString("text").trim()
        } finally {
            conn.disconnect()
        }
    }

    /** Google's online translator: much better English than the offline model. */
    private fun translateOnline(hindi: String): String? {
        val q = URLEncoder.encode(hindi, "UTF-8")
        val url = URL(
            "https://translate.googleapis.com/translate_a/single?client=gtx&sl=hi&tl=en&dt=t&q=$q"
        )
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 5000
        conn.readTimeout = 8000
        return try {
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val segments = JSONArray(body).getJSONArray(0)
            val sb = StringBuilder()
            for (i in 0 until segments.length()) {
                sb.append(segments.getJSONArray(i).getString(0))
            }
            sb.toString().trim()
        } finally {
            conn.disconnect()
        }
    }

    private fun translateOffline(hindi: String) {
        if (!modelReady) {
            setStatus("Internet nahi hai aur offline model abhi load nahi hua.")
            return
        }
        translator?.translate(hindi)
            ?.addOnSuccessListener { english -> typeResult(english, hindi) }
            ?.addOnFailureListener {
                setStatus("Translate nahi ho paya. Dobara try karein.")
            }
    }

    private fun typeResult(english: String, hindi: String) {
        currentInputConnection?.commitText("$english ", 1)
        setStatus("Ho gaya ✓  ($hindi)")
    }

    private fun setStatus(text: String) {
        statusView?.text = text
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        recognizer?.cancel()
        resetMic()
    }

    override fun onDestroy() {
        recognizer?.destroy()
        translator?.close()
        super.onDestroy()
    }
}
