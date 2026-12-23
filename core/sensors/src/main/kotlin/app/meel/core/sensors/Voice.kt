package app.meel.core.sensors

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener

/** Speaks short cues and lowers music while doing so. */
internal class Voice(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .build()
    private var isReady = false
    private var waiting: String? = null
    private val engine: TextToSpeech = TextToSpeech(context, ::onReady)

    private fun onReady(status: Int) {
        isReady = status == TextToSpeech.SUCCESS
        if (!isReady) return
        engine.setAudioAttributes(attributes)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = Unit

            override fun onDone(id: String) = release()

            @Deprecated("Android still requires it")
            override fun onError(id: String) = release()
        })
        waiting?.let(::say)
    }

    fun say(text: String) {
        if (!isReady) {
            waiting = text
            return
        }
        waiting = null
        audio.requestAudioFocus(focus)
        engine.speak(text, TextToSpeech.QUEUE_ADD, null, "cue")
    }

    fun close() {
        release()
        engine.shutdown()
    }

    private fun release() {
        audio.abandonAudioFocusRequest(focus)
    }
}
