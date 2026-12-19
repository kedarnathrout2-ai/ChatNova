package com.chatnova.app.ui.chat

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Voice to text for the input box. Uses the phone's own speech recognizer.
 * The caller must ask for the microphone permission first. The result is text only:
 * nothing is sent, the screen puts it in the input box and the user taps Send.
 * Callbacks run on the main thread.
 */
class DictationController(private val context: Context) {

    private var recognizer: SpeechRecognizer? = null

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    /** Starts one listening session. [onText] gets the best guess, [onFail] gets a short Hinglish line. */
    fun start(onText: (String) -> Unit, onFail: (String) -> Unit) {
        if (!isAvailable()) {
            onFail("Is phone par bolkar likhne ki suvidha nahi hai.")
            return
        }
        destroy()
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        ) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            SpeechRecognizer.createSpeechRecognizer(context)
        }
        recognizer = rec
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onResults(results: Bundle?) {
                val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                destroy()
                if (best.isNullOrBlank()) onFail("Kuch sunai nahi diya. Dobara bolein.") else onText(best)
            }

            override fun onError(error: Int) {
                destroy()
                onFail(
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            "Kuch sunai nahi diya. Dobara bolein."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            "Mic ki permission chahiye bolkar likhne ke liye."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Network issue hai. Offline bolkar likhne ke liye phone ki speech language download karein."
                        else -> "Bolkar likhna abhi nahi ho paya. Dobara try karein."
                    },
                )
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        rec.startListening(intent)
    }

    /** Stops listening. A final result may still arrive through the callback. */
    fun stop() {
        recognizer?.stopListening()
    }

    /** Releases the recognizer. Safe to call many times. */
    fun destroy() {
        recognizer?.setRecognitionListener(null)
        recognizer?.destroy()
        recognizer = null
    }
}
