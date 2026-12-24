package com.example.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class ArinVoiceController(
    private val context: Context,
    private val scope: CoroutineScope
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var lipSyncJob: Job? = null
    private var studioPlaybackJob: Job? = null
    @Volatile
    private var activeAudioTrack: AudioTrack? = null
    private var directRecordJob: Job? = null
    private var restartJob: Job? = null
    private var isDirectRecording = false
    private var finalUtteranceId: String? = null
    @Volatile
    private var syllablePulse: Float = 0f
    @Volatile
    private var isPauseSegment: Boolean = false

    // Continuous hands-free toggle state: 1 tap ON terus, tap lagi OFF
    private var continuousModeRequested = false
    private var isArinThinking = false
    private var activeOnFinalResult: ((String) -> Unit)? = null
    private var activeOnAudioFallback: ((ByteArray) -> Unit)? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _speakingMessageId = MutableStateFlow<Long?>(null)
    val speakingMessageId: StateFlow<Long?> = _speakingMessageId.asStateFlow()

    private val _mouthOpenness = MutableStateFlow(0f)
    val mouthOpenness: StateFlow<Float> = _mouthOpenness.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _activePlaybackSource = MutableStateFlow("Siaga")
    val activePlaybackSource: StateFlow<String> = _activePlaybackSource.asStateFlow()

    init {
        try {
            tts = TextToSpeech(context.applicationContext, this)
        } catch (e: Exception) {
            Log.e(TAG, "TTS creation failed", e)
        }
    }

    fun isTtsReady(): Boolean = ttsReady

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val idLocale = Locale("id", "ID")
            val result = tts?.setLanguage(idLocale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale.getDefault())
            }
            selectBestIndonesianFemaleVoice()
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    if (utteranceId?.startsWith("pause_") == true) {
                        isPauseSegment = true
                        syllablePulse = 0f
                    } else {
                        isPauseSegment = false
                        syllablePulse = 0.65f
                        _isSpeaking.value = true
                        startLipSyncOscillator()
                    }
                }

                override fun onDone(utteranceId: String?) {
                    if (utteranceId == null || utteranceId == finalUtteranceId) {
                        stopLipSync()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    stopLipSync()
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    stopLipSync()
                }

                override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                    isPauseSegment = false
                    syllablePulse = 1f
                }
            })
            ttsReady = true
        } else {
            Log.w(TAG, "TTS init failed with status $status")
        }
    }

    fun speak(
        text: String,
        messageId: Long?,
        speechRate: Float,
        speechPitch: Float,
        speechPauseMs: Int = 220,
        voiceVolume: Float = 1.0f
    ) {
        val cleanText = stripEmojiAndTags(text)
        if (cleanText.isBlank()) return

        // Pause active capture immediately while Arin speaks so mic won't record her own voice
        if (continuousModeRequested) {
            pauseCaptureKeepModeOn("Arin berbicara • Mic siaga otomatis...")
        }

        // Stop any active 48 kHz studio track before starting local TTS
        stopStudioAudioTrack()
        _activePlaybackSource.value = "Suara Lokal Alami"
        _speakingMessageId.value = messageId
        if (!ttsReady || tts == null) {
            simulateVisualSpeech(cleanText)
            return
        }

        _isSpeaking.value = true

        tts?.setSpeechRate(speechRate.coerceIn(0.65f, 1.45f))
        tts?.setPitch(speechPitch.coerceIn(0.75f, 1.35f))
        val ttsParams = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, voiceVolume.coerceIn(0.1f, 1.0f))
        }

        val baseId = "arin_${messageId ?: System.currentTimeMillis()}"
        val sentences = cleanText
            .split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (sentences.size <= 1 || speechPauseMs <= 0) {
            finalUtteranceId = baseId
            val res = tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, ttsParams, baseId)
            if (res == TextToSpeech.ERROR) {
                stopLipSync(resumeAfter = true)
            }
        } else {
            val lastIdx = sentences.lastIndex
            finalUtteranceId = "${baseId}_$lastIdx"
            var queuedOk = false
            sentences.forEachIndexed { idx, part ->
                val queueMode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                val res = tts?.speak(part, queueMode, ttsParams, "${baseId}_$idx")
                if (res == TextToSpeech.SUCCESS) queuedOk = true
                if (idx < lastIdx) {
                    tts?.playSilentUtterance(
                        speechPauseMs.coerceIn(80, 1200).toLong(),
                        TextToSpeech.QUEUE_ADD,
                        "pause_${baseId}_$idx"
                    )
                }
            }
            if (!queuedOk) {
                stopLipSync(resumeAfter = true)
            }
        }
    }

    /**
     * Plays 48 kHz mono PCM16 studio audio synthesized by Firebase AI Logic TTS,
     * driving Arin's lip-sync (`mouthOpenness`) directly from the real audio waveform RMS.
     */
    fun playStudioPcm48k(
        pcmBytes: ByteArray,
        sampleRate: Int = ArinVoiceIdentity.TARGET_SAMPLE_RATE,
        volume: Float = 1.0f,
        messageId: Long? = null,
        label: String = "Studio 48 kHz"
    ) {
        if (pcmBytes.size < 4) return
        if (continuousModeRequested) {
            pauseCaptureKeepModeOn("Arin berbicara • Mic siaga otomatis...")
        }
        runCatching { tts?.stop() }
        lipSyncJob?.cancel()
        stopStudioAudioTrack()

        _speakingMessageId.value = messageId
        _activePlaybackSource.value = label
        _isSpeaking.value = true

        studioPlaybackJob = scope.launch(Dispatchers.IO) {
            var track: AudioTrack? = null
            try {
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)

                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val fmt = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()

                track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(fmt)
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                activeAudioTrack = track
                val safeVol = volume.coerceIn(0.1f, 1.0f)
                track.setVolume(safeVol)
                track.play()

                // Stream ~30ms chunks so lip-sync reacts cleanly to every syllable & breath
                val chunkBytes = ((sampleRate * 2 * 30) / 1000).coerceAtLeast(1024).let { it - (it % 2) }
                var offset = 0
                var smoothedMouth = 0f
                while (isActive && offset < pcmBytes.size) {
                    val len = minOf(chunkBytes, pcmBytes.size - offset)
                    val written = track.write(pcmBytes, offset, len)
                    if (written <= 0) break

                    // Compute waveform RMS for exact syllable lip-sync
                    val sampleCount = len / 2
                    if (sampleCount > 0) {
                        var sumSq = 0.0
                        val buf = ByteBuffer.wrap(pcmBytes, offset, sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
                        for (i in 0 until sampleCount) {
                            val s = buf.short.toDouble()
                            sumSq += s * s
                        }
                        val rms = sqrt(sumSq / sampleCount).toFloat()
                        val target = (rms / 6200f).coerceIn(0f, 0.96f)
                        val alpha = if (target > smoothedMouth) 0.52f else 0.28f
                        smoothedMouth += (target - smoothedMouth) * alpha
                        _mouthOpenness.value = smoothedMouth.coerceIn(0f, 1f)
                    }
                    offset += len
                }
            } catch (e: Exception) {
                Log.w(TAG, "Studio 48kHz AudioTrack playback failed", e)
            } finally {
                runCatching {
                    track?.pause()
                    track?.flush()
                    track?.release()
                }
                if (activeAudioTrack === track) {
                    activeAudioTrack = null
                }
                stopLipSync(resumeAfter = true)
            }
        }
    }

    private fun stopStudioAudioTrack() {
        studioPlaybackJob?.cancel()
        studioPlaybackJob = null
        val t = activeAudioTrack
        activeAudioTrack = null
        if (t != null) {
            runCatching {
                t.pause()
                t.flush()
                t.stop()
                t.release()
            }
        }
    }

    private fun selectBestIndonesianFemaleVoice() {
        val engine = tts ?: return
        runCatching {
            val idVoices = engine.voices.orEmpty().filter {
                it.locale.language.equals("id", ignoreCase = true)
            }
            if (idVoices.isEmpty()) return@runCatching
            // Prefer local, high-quality, feminine Indonesian voices (never hardcoding vendor-specific IDs)
            val best = idVoices.sortedByDescending { v ->
                val name = v.name.lowercase()
                var score = v.quality
                if (!v.isNetworkConnectionRequired) score += 250
                if (listOf("female", "woman", "idg", "idc", "natural", "wavenet", "neural").any { it in name }) score += 180
                if (listOf("male", "man", "idd").any { it in name }) score -= 120
                score
            }.firstOrNull()
            if (best != null) {
                engine.voice = best
            }
        }.onFailure {
            Log.w(TAG, "Could not select preferred Indonesian female TTS voice", it)
        }
    }

    fun stopSpeaking() {
        stopStudioAudioTrack()
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS", e)
        }
        stopLipSync()
    }

    fun startListening(
        onFinalResult: (String) -> Unit,
        onAudioRecordedFallback: (ByteArray) -> Unit = {}
    ) {
        scope.launch(Dispatchers.Main) {
            _voiceError.value = null
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                continuousModeRequested = false
                _isListening.value = false
                _voiceError.value = "Izin mikrofon belum diberikan."
                return@launch
            }

            activeOnFinalResult = onFinalResult
            activeOnAudioFallback = onAudioRecordedFallback
            continuousModeRequested = true
            _isListening.value = true

            stopSpeakingInternal(resumeAfter = false)
            startRecognitionSession()
        }
    }

    fun notifyArinThinking(thinking: Boolean) {
        scope.launch(Dispatchers.Main) {
            isArinThinking = thinking
            if (!continuousModeRequested) return@launch
            if (thinking) {
                pauseCaptureKeepModeOn("Arin berpikir • Mic tetap ON...")
            } else if (!_isSpeaking.value) {
                scheduleAutoResume(450L)
            }
        }
    }

    private fun pauseCaptureKeepModeOn(statusText: String) {
        restartJob?.cancel()
        restartJob = null
        if (isDirectRecording) {
            isDirectRecording = false
            directRecordJob?.cancel()
            directRecordJob = null
        }
        destroyRecognizerSafely()
        _micLevel.value = 0f
        if (continuousModeRequested) {
            _isListening.value = true
            _partialTranscript.value = statusText
        }
    }

    private fun scheduleAutoResume(delayMs: Long = 500L) {
        if (!continuousModeRequested || isArinThinking || _isSpeaking.value) return
        restartJob?.cancel()
        restartJob = scope.launch(Dispatchers.Main) {
            if (continuousModeRequested && !isArinThinking && !_isSpeaking.value) {
                _isListening.value = true
                if (_partialTranscript.value.isBlank()) {
                    _partialTranscript.value = "Mic ON terus • Ketuk lagi untuk matikan"
                }
            }
            delay(delayMs)
            if (continuousModeRequested && !isArinThinking && !_isSpeaking.value) {
                startRecognitionSession()
            }
        }
    }

    private fun startRecognitionSession() {
        if (!continuousModeRequested) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            continuousModeRequested = false
            _isListening.value = false
            _voiceError.value = "Izin mikrofon belum diberikan."
            return
        }

        val onFinalResult = activeOnFinalResult ?: return
        val onAudioRecordedFallback = activeOnAudioFallback ?: {}

        destroyRecognizerSafely()
        if (isDirectRecording) {
            isDirectRecording = false
            directRecordJob?.cancel()
            directRecordJob = null
        }

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Log.i(TAG, "SpeechRecognizer unavailable, falling back to AudioRecord direct capture")
            startDirectAudioCapture(onAudioRecordedFallback)
            return
        }

        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer
            var gotResult = false
            var speechStarted = false
            var readyTimestamp = System.currentTimeMillis()

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (!continuousModeRequested) return
                    readyTimestamp = System.currentTimeMillis()
                    _isListening.value = true
                    _partialTranscript.value = "Mic ON terus • Silakan bicara..."
                }

                override fun onBeginningOfSpeech() {
                    if (!continuousModeRequested) return
                    speechStarted = true
                    _partialTranscript.value = "Mendengarkan suaramu..."
                }

                override fun onRmsChanged(rmsdB: Float) {
                    if (!continuousModeRequested) return
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.08f, 1f)
                    _micLevel.value = normalized
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _micLevel.value = 0f
                }

                override fun onError(error: Int) {
                    Log.w(TAG, "SpeechRecognizer error code: $error (speechStarted=$speechStarted, continuous=$continuousModeRequested)")
                    _micLevel.value = 0f
                    destroyRecognizerSafely()

                    if (!continuousModeRequested) {
                        _isListening.value = false
                        _partialTranscript.value = ""
                        return
                    }

                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        continuousModeRequested = false
                        _isListening.value = false
                        _partialTranscript.value = ""
                        _voiceError.value = "Izin mikrofon belum diberikan."
                        return
                    }

                    val elapsedSinceReady = System.currentTimeMillis() - readyTimestamp
                    val instantFalseError = !speechStarted && elapsedSinceReady < 1500L &&
                        (error == SpeechRecognizer.ERROR_NO_MATCH ||
                            error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                            error == SpeechRecognizer.ERROR_AUDIO)

                    if (!gotResult && (shouldFallbackToDirectAudio(error) || instantFalseError)) {
                        Log.i(TAG, "Switching to direct AudioRecord capture after error $error")
                        startDirectAudioCapture(onAudioRecordedFallback)
                        return
                    }

                    // Keep mic ON continuously on silence / no-match / busy
                    if (isBenignContinuousError(error)) {
                        _isListening.value = true
                        _partialTranscript.value = "Mic ON terus • Menunggu suaramu..."
                        scheduleAutoResume(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 900L else 420L)
                    } else {
                        _isListening.value = true
                        _partialTranscript.value = "Mic ON • Menyambung ulang..."
                        scheduleAutoResume(1000L)
                    }
                }

                override fun onResults(results: Bundle?) {
                    gotResult = true
                    _micLevel.value = 0f
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull().orEmpty().trim()
                    destroyRecognizerSafely()

                    if (text.isNotEmpty()) {
                        _partialTranscript.value = ""
                        onFinalResult(text)
                    }

                    if (continuousModeRequested) {
                        _isListening.value = true
                        if (!isArinThinking && !_isSpeaking.value) {
                            _partialTranscript.value = "Mic ON terus • Silakan bicara lagi..."
                            scheduleAutoResume(550L)
                        }
                    } else {
                        _isListening.value = false
                        _partialTranscript.value = ""
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (!continuousModeRequested) return
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val partial = matches?.firstOrNull().orEmpty()
                    if (partial.isNotBlank()) {
                        _partialTranscript.value = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "id-ID")
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            }
            recognizer.startListening(intent)
            _isListening.value = true
        } catch (e: Exception) {
            Log.e(TAG, "Failed starting speech recognizer, switching to AudioRecord", e)
            destroyRecognizerSafely()
            startDirectAudioCapture(onAudioRecordedFallback)
        }
    }

    private fun isBenignContinuousError(errorCode: Int): Boolean =
        errorCode == SpeechRecognizer.ERROR_NO_MATCH ||
            errorCode == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
            errorCode == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
            errorCode == SpeechRecognizer.ERROR_CLIENT

    private fun shouldFallbackToDirectAudio(errorCode: Int): Boolean {
        return errorCode == SpeechRecognizer.ERROR_NETWORK ||
            errorCode == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
            errorCode == SpeechRecognizer.ERROR_SERVER ||
            errorCode == SpeechRecognizer.ERROR_CLIENT ||
            errorCode == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
            errorCode == 11 || // ERROR_SERVER_DISCONNECTED
            errorCode == 12 || // ERROR_LANGUAGE_NOT_SUPPORTED
            errorCode == 13 || // ERROR_LANGUAGE_UNAVAILABLE
            errorCode == 14    // ERROR_CANNOT_CHECK_SUPPORT
    }

    @SuppressLint("MissingPermission")
    private fun startDirectAudioCapture(onAudioRecorded: (ByteArray) -> Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            _voiceError.value = "Izin mikrofon belum diberikan."
            return
        }

        if (!continuousModeRequested) return
        directRecordJob?.cancel()
        isDirectRecording = true
        _isListening.value = true
        _partialTranscript.value = "Mic ON terus (Langsung) • Ketuk lagi untuk matikan"

        directRecordJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 16000
            val channelConfig = AudioFormat.CHANNEL_IN_MONO
            val audioFormat = AudioFormat.ENCODING_PCM_16BIT
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
            val bufferSize = maxOf(minBuf, sampleRate * 2)

            var audioRecord: AudioRecord? = null
            val pcmStream = ByteArrayOutputStream()
            var hasHeardSpeech = false
            var silentTicks = 0

            try {
                audioRecord = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    channelConfig,
                    audioFormat,
                    bufferSize
                )
                if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                    audioRecord.release()
                    audioRecord = AudioRecord(
                        MediaRecorder.AudioSource.VOICE_RECOGNITION,
                        sampleRate,
                        channelConfig,
                        audioFormat,
                        bufferSize
                    )
                }

                if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                    withContext(Dispatchers.Main) {
                        isDirectRecording = false
                        continuousModeRequested = false
                        _isListening.value = false
                        _micLevel.value = 0f
                        _partialTranscript.value = ""
                        _voiceError.value = "Perangkat/emulator tidak memiliki input audio mikrofon aktif. Pastikan mikrofon diaktifkan atau gunakan ketik teks."
                    }
                    return@launch
                }

                audioRecord.startRecording()
                val readBuf = ShortArray(1024)
                val startTime = System.currentTimeMillis()
                val maxDurationMs = 12_000L

                while (isActive && isDirectRecording && (System.currentTimeMillis() - startTime) < maxDurationMs) {
                    val readCount = audioRecord.read(readBuf, 0, readBuf.size)
                    if (readCount > 0) {
                        var sumSquares = 0.0
                        val byteBuffer = ByteBuffer.allocate(readCount * 2).order(ByteOrder.LITTLE_ENDIAN)
                        for (i in 0 until readCount) {
                            val s = readBuf[i]
                            byteBuffer.putShort(s)
                            sumSquares += (s * s).toDouble()
                        }
                        pcmStream.write(byteBuffer.array())

                        val rms = sqrt(sumSquares / readCount).toFloat()
                        val level = (rms / 4500f).coerceIn(0.08f, 1f)
                        _micLevel.value = level

                        if (rms > 650f) {
                            hasHeardSpeech = true
                            silentTicks = 0
                        } else if (hasHeardSpeech) {
                            silentTicks++
                            if (silentTicks > 26) { // ~1.6s silence after speech
                                break
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "AudioRecord capture error", e)
                withContext(Dispatchers.Main) {
                    isDirectRecording = false
                    if (!continuousModeRequested) {
                        _isListening.value = false
                        _micLevel.value = 0f
                        _partialTranscript.value = ""
                    } else {
                        continuousModeRequested = false
                        _isListening.value = false
                        _micLevel.value = 0f
                        _partialTranscript.value = ""
                        _voiceError.value = "Mikrofon gagal merekam: ${e.localizedMessage ?: "error perangkat"}."
                    }
                }
                return@launch
            } finally {
                runCatching {
                    audioRecord?.stop()
                    audioRecord?.release()
                }
            }

            val pcmBytes = pcmStream.toByteArray()
            withContext(Dispatchers.Main) {
                isDirectRecording = false
                _micLevel.value = 0f
                val shouldKeepListening = continuousModeRequested
                if (shouldKeepListening && hasHeardSpeech && pcmBytes.size >= 3200) {
                    val wavBytes = wrapPcmAsWav(pcmBytes, sampleRate, 1, 16)
                    onAudioRecorded(wavBytes)
                    if (!isArinThinking && !_isSpeaking.value) {
                        _partialTranscript.value = "Mic ON terus • Memproses suara..."
                        scheduleAutoResume(600L)
                    }
                } else if (shouldKeepListening) {
                    // Stay ON continuously even during silence
                    _isListening.value = true
                    _partialTranscript.value = "Mic ON terus • Menunggu suaramu..."
                    scheduleAutoResume(350L)
                } else {
                    _isListening.value = false
                    _partialTranscript.value = ""
                }
            }
        }
    }

    private fun wrapPcmAsWav(pcmData: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val totalDataLen = pcmData.size + 36
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // Subchunk1Size for PCM
            putShort(1.toShort()) // AudioFormat = PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort((channels * bitsPerSample / 8).toShort()) // BlockAlign
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmData.size)
        }.array()
        return header + pcmData
    }

    fun stopListening() {
        scope.launch(Dispatchers.Main) {
            continuousModeRequested = false
            restartJob?.cancel()
            restartJob = null
            if (isDirectRecording) {
                isDirectRecording = false
                directRecordJob?.cancel()
                directRecordJob = null
            }
            destroyRecognizerSafely()
            _isListening.value = false
            _micLevel.value = 0f
            _partialTranscript.value = ""
        }
    }

    private fun stopSpeakingInternal(resumeAfter: Boolean) {
        stopStudioAudioTrack()
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS", e)
        }
        stopLipSync(resumeAfter = resumeAfter)
    }

    private fun destroyRecognizerSafely() {
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    fun clearError() {
        _voiceError.value = null
    }

    fun reportError(message: String) {
        _voiceError.value = message
    }

    private fun startLipSyncOscillator() {
        lipSyncJob?.cancel()
        lipSyncJob = scope.launch(Dispatchers.Default) {
            var tick = 0f
            var smoothed = _mouthOpenness.value.coerceIn(0f, 1f)
            while (isActive && _isSpeaking.value) {
                tick += 0.22f
                val pulse = syllablePulse
                syllablePulse = (pulse * 0.78f).coerceAtLeast(0f)
                val target = if (isPauseSegment) {
                    0.04f
                } else {
                    val cadence = (abs(sin(tick)) * 0.56f + abs(sin(tick * 1.73f + 0.6f)) * 0.30f + abs(sin(tick * 0.43f)) * 0.14f)
                    val breathDip = (0.82f + 0.18f * sin(tick * 0.31f))
                    ((cadence * breathDip) + pulse * 0.32f).coerceIn(0.08f, 0.96f)
                }
                val alpha = if (target > smoothed) 0.42f else 0.24f
                smoothed += (target - smoothed) * alpha
                _mouthOpenness.value = smoothed.coerceIn(0f, 1f)
                delay(33L)
            }
        }
    }

    private fun simulateVisualSpeech(text: String) {
        lipSyncJob?.cancel()
        isPauseSegment = false
        syllablePulse = 0.6f
        _isSpeaking.value = true
        val durationMs = (text.length * 42L).coerceIn(1200L, 4500L)
        lipSyncJob = scope.launch(Dispatchers.Default) {
            val start = System.currentTimeMillis()
            var tick = 0f
            var smoothed = _mouthOpenness.value.coerceIn(0f, 1f)
            while (isActive && System.currentTimeMillis() - start < durationMs) {
                tick += 0.23f
                val pulse = syllablePulse
                syllablePulse = (pulse * 0.80f).coerceAtLeast(0f)
                val cadence = (abs(sin(tick)) * 0.58f + abs(sin(tick * 1.68f + 0.4f)) * 0.28f + 0.10f)
                val target = (cadence + pulse * 0.22f).coerceIn(0.10f, 0.94f)
                val alpha = if (target > smoothed) 0.40f else 0.22f
                smoothed += (target - smoothed) * alpha
                _mouthOpenness.value = smoothed.coerceIn(0f, 1f)
                delay(33L)
            }
            stopLipSync()
        }
    }

    private fun stopLipSync(resumeAfter: Boolean = true) {
        lipSyncJob?.cancel()
        isPauseSegment = false
        syllablePulse = 0f
        _isSpeaking.value = false
        _speakingMessageId.value = null
        _mouthOpenness.value = 0f
        if (resumeAfter && continuousModeRequested && !isArinThinking) {
            scope.launch(Dispatchers.Main) {
                scheduleAutoResume(450L)
            }
        }
    }

    private fun stripEmojiAndTags(input: String): String {
        return input
            .replace("[Respons Placeholder Lokal]", "")
            .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun mapSpeechError(errorCode: Int): String? = when (errorCode) {
        SpeechRecognizer.ERROR_NO_MATCH -> "Suara belum terdengar jelas. Coba ucapkan sekali lagi ya."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Tidak ada suara yang terdeteksi."
        SpeechRecognizer.ERROR_AUDIO -> "Gangguan input mikrofon (ERROR_AUDIO). Pastikan mic perangkat/emulator aktif."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Izin mikrofon belum diberikan."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Pengenalan suara sedang sibuk. Tunggu sebentar lalu coba lagi ya."
        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "Terlalu banyak permintaan suara. Coba sesaat lagi."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "Pengenalan suara butuh koneksi internet atau paket bahasa offline."
        SpeechRecognizer.ERROR_CLIENT -> null
        else -> "Pengenalan suara terhenti (kode $errorCode)."
    }

    fun release() {
        continuousModeRequested = false
        restartJob?.cancel()
        lipSyncJob?.cancel()
        stopStudioAudioTrack()
        directRecordJob?.cancel()
        isDirectRecording = false
        try {
            tts?.stop()
            tts?.shutdown()
            destroyRecognizerSafely()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing voice controller", e)
        }
    }

    companion object {
        private const val TAG = "ArinVoiceController"
    }
}
