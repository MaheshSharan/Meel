package app.meel.core.sensors

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "Voice"

/** An engine that never starts must not collect cues for a whole run. */
private const val MOST_WAITING = 3

/** The cues are written in English, so they are read in the phone's own kind of English, or else in that of the US. */
internal fun cueLocale(phone: Locale): Locale = if (phone.language == Locale.ENGLISH.language) phone else Locale.US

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
    private val waiting = ArrayDeque<String>()

    /** Cues handed to the engine and not over yet. It reports back on its own thread. */
    private val unspoken = AtomicInteger()
    private val engine: TextToSpeech = TextToSpeech(context, ::onReady)

    private fun onReady(status: Int) {
        isReady = status == TextToSpeech.SUCCESS
        if (!isReady) {
            Log.w(TAG, "Speech engine did not start, status $status")
            return
        }
        // A voice of another language would read the English words by its own rules.
        if (engine.setLanguage(cueLocale(Locale.getDefault())) < TextToSpeech.LANG_AVAILABLE) Log.w(TAG, "The speech engine has no English voice")
        engine.setAudioAttributes(attributes)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = Unit

            override fun onDone(id: String) = finished()

            @Deprecated("Android still requires it")
            override fun onError(id: String) {
                Log.w(TAG, "A cue could not be spoken")
                finished()
            }
        })
        while (waiting.isNotEmpty()) say(waiting.removeFirst())
    }

    fun say(text: String) {
        if (!isReady) {
            waiting += text
            if (waiting.size > MOST_WAITING) waiting.removeFirst()
            return
        }
        unspoken.incrementAndGet()
        // Speak anyway: without focus the cue only competes with music. Android 17 refuses it outside a foreground service.
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) Log.w(TAG, "No audio focus for the cue")
        if (engine.speak(text, TextToSpeech.QUEUE_ADD, null, "cue") != TextToSpeech.SUCCESS) {
            Log.w(TAG, "The speech engine refused a cue")
            finished()
        }
    }

    fun close() {
        release()
        engine.shutdown()
    }

    /** Music stays low until the last cue in the queue is over. */
    private fun finished() {
        if (unspoken.decrementAndGet() <= 0) release()
    }

    private fun release() {
        audio.abandonAudioFocusRequest(focus)
    }
}
