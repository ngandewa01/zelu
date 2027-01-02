package com.koolicream.zelu

// Zelu listens by itself on the Say it page, instead of handing over to Google's voice popup. The popup was asked to work
// offline in English (India), and on a phone without that language pack it only said "Voice search isn't available".
// The phone's on-device voice is used where it has one; if it can't do English (India), the phone's usual voice service is tried.

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal class VoiceListen(private val ctx: Context, private val onHeard: (String) -> Unit) {
    var listening by mutableStateOf(false); private set
    var words by mutableStateOf(""); private set
    var level by mutableFloatStateOf(0f); private set
    var trouble by mutableStateOf<String?>(null); private set
    private var rec: SpeechRecognizer? = null
    private var onDevice = false

    /** Whether this phone has any voice service Zelu can use. */
    val available: Boolean get() = SpeechRecognizer.isRecognitionAvailable(ctx) || (Build.VERSION.SDK_INT >= 33 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx))

    fun start() {
        stop(); trouble = null; words = ""
        onDevice = Build.VERSION.SDK_INT >= 33 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)
        begin()
    }

    private fun begin() {
        val r = try { if (onDevice && Build.VERSION.SDK_INT >= 33) SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx) else SpeechRecognizer.createSpeechRecognizer(ctx) }
            catch (e: Exception) { CrashLog.warn("VoiceListen", e); null }
        if (r == null) { trouble = "This phone has no voice service. Type it below instead."; return }
        rec = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { listening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { level = 0f }
            override fun onPartialResults(partial: Bundle?) { partial?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { if (it.isNotBlank()) words = it } }
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onResults(results: Bundle?) {
                val said = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() } ?: words
                finish(); if (said.isNotBlank()) onHeard(said) else trouble = "Didn't catch that. Tap the mic and try again."
            }
            override fun onError(error: Int) {
                // The phone's own voice can't do English (India) yet: try its usual voice service once.
                if (onDevice && (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE || error == SpeechRecognizer.ERROR_SERVER)
                    && SpeechRecognizer.isRecognitionAvailable(ctx)) { release(); onDevice = false; begin(); return }
                finish()
                trouble = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that. Tap the mic and try again."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> "Voice needs the internet on this phone. Type it below, or try again when you're online."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Zelu needs the microphone to hear you. You can allow it in the phone's settings."
                    else -> "Voice didn't work just now. Type it below, or try again."
                }
            }
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        try { r.startListening(i); listening = true } catch (e: Exception) { CrashLog.warn("VoiceListen.start", e); finish(); trouble = "Voice didn't work just now. Type it below, or try again." }
    }

    /** Stops listening; what was heard so far is still used. */
    fun stop() { rec?.stopListening() }

    private fun finish() { listening = false; level = 0f; release() }
    private fun release() { try { rec?.destroy() } catch (_: Exception) { }; rec = null }
    fun close() { finish() }
}
