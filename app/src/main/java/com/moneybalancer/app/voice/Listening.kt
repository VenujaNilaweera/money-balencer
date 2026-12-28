package com.moneybalancer.app.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

sealed interface Speech {
    data class Partly(val text: String) : Speech
    data class Heard(val text: String) : Speech
    data class Failed(val message: String) : Speech
}

/**
 * Listens once, using the phone's own speech service. From Android 12 the on-device one is used where
 * the phone has it; otherwise the service is asked to stay offline, but it may use the internet.
 * Collect this on the main thread, with the microphone permission granted.
 */
fun listen(context: Context): Flow<Speech> = callbackFlow {
    val canStayOnPhone = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    if (!canStayOnPhone && !SpeechRecognizer.isRecognitionAvailable(context)) {
        trySend(Speech.Failed("This phone has no speech service. Installing the Google app adds one."))
        close()
        return@callbackFlow
    }

    var recognizer: SpeechRecognizer? = null
    fun start(onPhone: Boolean) {
        recognizer?.destroy()
        recognizer = if (onPhone && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        else SpeechRecognizer.createSpeechRecognizer(context)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onPartialResults(results: Bundle?) {
                results.best()?.let { trySend(Speech.Partly(it)) }
            }

            override fun onResults(results: Bundle?) {
                trySend(results.best()?.let(Speech::Heard) ?: Speech.Failed(NOTHING_HEARD))
                close()
            }

            override fun onError(error: Int) {
                // The on-device service may not have the language yet; the usual one may.
                if (onPhone && error in LANGUAGE_MISSING) return start(onPhone = false)
                trySend(Speech.Failed(messageFor(error)))
                close()
            }

            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(level: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(type: Int, params: Bundle?) = Unit
        })
        val english = Locale.getDefault().takeIf { it.language == "en" } ?: Locale.US
        recognizer?.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, english.toLanguageTag())
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true),
        )
    }
    start(canStayOnPhone)
    awaitClose { recognizer?.destroy() }
}

private fun Bundle?.best(): String? =
    this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }

private const val NOTHING_HEARD = "Nothing was heard. Try again a little closer to the phone."

/** ERROR_LANGUAGE_NOT_SUPPORTED and ERROR_LANGUAGE_UNAVAILABLE, which older Android versions lack. */
private val LANGUAGE_MISSING = 12..13

private fun messageFor(error: Int) = when (error) {
    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> NOTHING_HEARD
    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
        "Your phone's speech service needs the internet for this, or English downloaded for offline use."
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "The microphone isn't allowed."
    in LANGUAGE_MISSING -> "Your phone's speech service doesn't have English yet."
    else -> "The speech service stopped. Try again, or type it."
}
