package com.example.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.abs

private const val TAG = "VoiceInputOutput"

class VoiceOutputManager(context: Context) {

    private var tts: TextToSpeech? = null
    private var isReady = false
    private var amharicSupported = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isReady = true
                val amharicLocale = Locale.Builder().setLanguage("am").setRegion("ET").build()
                val availability = tts?.isLanguageAvailable(amharicLocale)
                    ?: TextToSpeech.LANG_NOT_SUPPORTED
                amharicSupported = availability >= TextToSpeech.LANG_AVAILABLE
                if (amharicSupported) {
                    tts?.language = amharicLocale
                } else {
                    tts?.language = Locale.getDefault()
                }
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                    }
                })
            }
        }
    }

    fun speak(
        amharicText: String,
        englishFallback: String,
        speechRate: Float = 0.95f
    ) {
        if (!isReady) return
        val engine = tts ?: return
        engine.setSpeechRate(speechRate.coerceIn(0.6f, 1.5f))
        val textToSpeak = if (amharicSupported) {
            amharicText
        } else {
            englishFallback.ifBlank { amharicText }
        }
        val utteranceId = "selam_${System.currentTimeMillis()}"
        engine.speak(textToSpeak, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stop() {
        tts?.stop()
        _isSpeaking.value = false
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}

class VoiceInputManager(private val context: Context) {

    private var speechRecognizer: SpeechRecognizer? = null

    fun isSpeechRecognitionAvailable(): Boolean {
        return SpeechRecognizer.isRecognitionAvailable(context)
    }

    fun startSpeechRecognition(
        languageTag: String = "am-ET",
        onRmsChanged: (Float) -> Unit,
        onPartialResult: (String) -> Unit,
        onFinalResult: (String) -> Unit,
        onError: (String, Int) -> Unit
    ) {
        stopSpeechRecognition()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("On-device speech recognition service is unavailable.", -1)
            return
        }

        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                onRmsChanged(normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                onRmsChanged(0f)
            }

            override fun onError(error: Int) {
                onRmsChanged(0f)
                val msg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission needed."
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech service network issue."
                    SpeechRecognizer.ERROR_NO_MATCH -> "Could not catch speech clearly. Try again."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "Device speech recognizer does not support this language; switch to Gemini Audio AI."
                    else -> "Speech recognition error ($error)."
                }
                onError(msg, error)
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val top = matches?.firstOrNull().orEmpty().trim()
                if (top.isNotEmpty()) {
                    onFinalResult(top)
                } else {
                    onError("No speech recognized.", SpeechRecognizer.ERROR_NO_MATCH)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (partial.isNotBlank()) onPartialResult(partial)
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 700L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 600L)
        }
        recognizer.startListening(intent)
    }

    fun stopSpeechRecognition() {
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }
}

class WavAudioRecorder(private val context: Context) {

    @Volatile
    private var isRecording = false
    private val sampleRate = 16000
    private val pcmStream = ByteArrayOutputStream()

    @SuppressLint("MissingPermission")
    suspend fun recordUntilStopped(
        maxDurationMs: Long = 8_000L,
        autoStopOnSilence: Boolean = true,
        onAmplitude: (Float) -> Unit
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext Result.failure(SecurityException("RECORD_AUDIO permission required"))
        }

        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf * 2
        )

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return@withContext Result.failure(IllegalStateException("Microphone hardware failed to initialize"))
        }

        pcmStream.reset()
        isRecording = true
        val buffer = ByteArray(minBuf)
        val startedAt = System.currentTimeMillis()
        var speechDetected = false
        var lastSpeechAt = startedAt
        var speechFrames = 0

        try {
            recorder.startRecording()
            while (isRecording && (System.currentTimeMillis() - startedAt) < maxDurationMs) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0) {
                    pcmStream.write(buffer, 0, read)
                    val peak = computeNormalizedAmplitude(buffer, read)
                    onAmplitude(peak)

                    val now = System.currentTimeMillis()
                    if (peak >= 0.08f) {
                        speechFrames++
                        if (speechFrames >= 2) {
                            speechDetected = true
                        }
                        lastSpeechAt = now
                    } else if (autoStopOnSilence && speechDetected &&
                        (now - lastSpeechAt) >= 1100L &&
                        (now - startedAt) >= 1200L
                    ) {
                        break
                    }
                }
            }
            onAmplitude(0f)
            val pcmData = pcmStream.toByteArray()
            if (pcmData.size < 3200) {
                return@withContext Result.failure(IllegalStateException("Recording too short. Please speak clearly."))
            }
            Result.success(wrapPcmAsWav(pcmData, sampleRate, 1, 16))
        } catch (e: Exception) {
            Log.e(TAG, "Audio recording error", e)
            Result.failure(e)
        } finally {
            isRecording = false
            runCatching { recorder.stop() }
            recorder.release()
        }
    }

    fun stopRecording() {
        isRecording = false
    }

    private fun computeNormalizedAmplitude(buffer: ByteArray, length: Int): Float {
        var maxSample = 0
        var i = 0
        while (i + 1 < length) {
            val low = buffer[i].toInt() and 0xFF
            val high = buffer[i + 1].toInt() shl 8
            val sample = abs((high or low).toShort().toInt())
            if (sample > maxSample) maxSample = sample
            i += 2
        }
        return (maxSample / 18000f).coerceIn(0f, 1f)
    }

    private fun wrapPcmAsWav(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val totalDataLen = pcmData.size + 36
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(totalDataLen)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort((channels * bitsPerSample / 8).toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(pcmData.size)

        return header.array() + pcmData
    }
}
