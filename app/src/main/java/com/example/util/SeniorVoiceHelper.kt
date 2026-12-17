package com.example.util

import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

@Stable
class SeniorVoiceGuide(
    context: android.content.Context
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var pendingText: String? = null
    private var isShutdown = false

    var isReady by mutableStateOf(false)
        private set

    var isSpeaking by mutableStateOf(false)
        private set

    var unavailable by mutableStateOf(false)
        private set

    init {
        val engine = TextToSpeech(context.applicationContext) { status ->
            mainHandler.post {
                if (isShutdown) return@post
                if (status == TextToSpeech.SUCCESS) {
                    val activeEngine = tts ?: return@post
                    val trLocale = Locale.forLanguageTag("tr-TR")
                    val result = activeEngine.setLanguage(trLocale)
                    if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                        activeEngine.language = Locale.getDefault()
                    }
                    activeEngine.setSpeechRate(0.88f)
                    activeEngine.setPitch(1.0f)
                    activeEngine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            mainHandler.post { if (!isShutdown) isSpeaking = true }
                        }

                        override fun onDone(utteranceId: String?) {
                            mainHandler.post { if (!isShutdown) isSpeaking = false }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            mainHandler.post { if (!isShutdown) isSpeaking = false }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            mainHandler.post { if (!isShutdown) isSpeaking = false }
                        }
                    })
                    isReady = true
                    pendingText?.let { text ->
                        pendingText = null
                        speak(text)
                    }
                } else {
                    unavailable = true
                }
            }
        }
        tts = engine
    }

    fun speak(text: String) {
        if (unavailable || isShutdown) return
        if (!isReady) {
            pendingText = text
            return
        }
        val engine = tts ?: return
        isSpeaking = true
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "guvenli_adim_guide")
    }

    fun stop() {
        pendingText = null
        isSpeaking = false
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        isShutdown = true
        pendingText = null
        isSpeaking = false
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }
}

@Composable
fun rememberSeniorVoiceGuide(): SeniorVoiceGuide {
    val context = LocalContext.current
    val guide = remember(context) { SeniorVoiceGuide(context) }
    DisposableEffect(guide) {
        onDispose { guide.shutdown() }
    }
    return guide
}
