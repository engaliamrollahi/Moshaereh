package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.NetworkConnectivityHelper
import com.example.domain.PoetryTurn
import com.example.domain.TtsPlaybackState
import com.example.domain.VoiceGender
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.LinkedHashMap
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

private const val TAG = "PersianTtsManager"
private const val FEMALE_VOICE_NAME = "Kore"
private const val MALE_VOICE_NAME = "Charon"
private const val TTS_SYNTHESIS_TIMEOUT_MS = 14_000L
private const val DEFAULT_SAMPLE_RATE = 24_000
private const val MAX_CACHED_CLIPS = 50

// Fastest lite TTS model tried first to keep cloud latency minimal
private val GEMINI_TTS_MODELS = listOf(
    "gemini-3.8-flash-lite-tts",
    "gemini-3.8-flash-tts",
    "gemini-3.1-flash-tts-preview"
)

private data class CachedAudioClip(
    val bytes: ByteArray,
    val mimeType: String
)

class PersianTtsManager(
    context: Context,
    private val connectivityHelper: NetworkConnectivityHelper = NetworkConnectivityHelper(context)
) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _playbackState = MutableStateFlow(TtsPlaybackState())
    val playbackState: StateFlow<TtsPlaybackState> = _playbackState.asStateFlow()

    private val audioCache = object : LinkedHashMap<String, CachedAudioClip>(MAX_CACHED_CLIPS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedAudioClip>?): Boolean {
            return size > MAX_CACHED_CLIPS
        }
    }

    private var activeJob: Job? = null
    @Volatile private var activeAudioTrack: AudioTrack? = null
    @Volatile private var activeMediaPlayer: MediaPlayer? = null
    private var localTts: TextToSpeech? = null
    private var localTtsReady: Boolean = false
    private var localPersianSupported: Boolean = false

    init {
        // Pre-warm on-device TextToSpeech immediately so first verse speaks with minimal latency
        scope.launch {
            ensureLocalTtsInitialized()
        }
    }

    fun speakVerse(
        turnId: Int,
        verse: String,
        voiceGender: VoiceGender
    ) {
        val current = _playbackState.value
        if (current.speakingTurnId == turnId && !current.isPlayingAll) {
            stop()
            return
        }
        stopInternal()
        activeJob = scope.launch {
            _playbackState.update {
                TtsPlaybackState(
                    loadingTurnId = turnId,
                    isPlayingAll = false,
                    error = null
                )
            }
            try {
                playSingleVerseSuspending(
                    turnId = turnId,
                    verse = verse,
                    voiceGender = voiceGender,
                    keepPlayingAllFlag = false
                )
                _playbackState.update { TtsPlaybackState() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Playback failed for turn $turnId", e)
                _playbackState.update {
                    TtsPlaybackState(error = e.localizedMessage ?: "خطا در پخش صوتی بیت.")
                }
            }
        }
    }

    fun playAllVerses(
        turns: List<PoetryTurn>,
        voiceGender: VoiceGender
    ) {
        if (turns.isEmpty()) return
        if (_playbackState.value.isPlayingAll) {
            stop()
            return
        }
        stopInternal()
        activeJob = scope.launch {
            try {
                for (turn in turns) {
                    currentCoroutineContext().ensureActive()
                    _playbackState.update {
                        TtsPlaybackState(
                            loadingTurnId = turn.id,
                            isPlayingAll = true,
                            error = null
                        )
                    }
                    playSingleVerseSuspending(
                        turnId = turn.id,
                        verse = turn.verse,
                        voiceGender = voiceGender,
                        keepPlayingAllFlag = true
                    )
                }
                _playbackState.update { TtsPlaybackState() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Play-all failed", e)
                _playbackState.update {
                    TtsPlaybackState(error = e.localizedMessage ?: "خطا در خوانش ابیات.")
                }
            }
        }
    }

    fun prefetchVerse(verse: String, voiceGender: VoiceGender) {
        val cleanVerse = sanitizeVerseText(verse)
        if (cleanVerse.isBlank() || localPersianSupported || !connectivityHelper.isOnline()) return
        val cacheKey = "${voiceGender.name}:$cleanVerse"
        if (synchronized(audioCache) { audioCache.containsKey(cacheKey) }) return

        scope.launch {
            val clip = synthesizeWithGeminiTts(cleanVerse, voiceGender)
            if (clip != null) {
                synchronized(audioCache) { audioCache[cacheKey] = clip }
            }
        }
    }

    fun stop() {
        stopInternal()
        _playbackState.update { TtsPlaybackState() }
    }

    fun clearError() {
        _playbackState.update { it.copy(error = null) }
    }

    private fun stopInternal() {
        activeJob?.cancel()
        activeJob = null
        releaseCurrentAudioOutput()
    }

    private fun releaseCurrentAudioOutput() {
        try {
            activeAudioTrack?.let { track ->
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                }
                track.flush()
                track.release()
            }
        } catch (_: Exception) {
        } finally {
            activeAudioTrack = null
        }

        try {
            activeMediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.stop()
                }
                player.release()
            }
        } catch (_: Exception) {
        } finally {
            activeMediaPlayer = null
        }

        try {
            localTts?.stop()
        } catch (_: Exception) {
        }
    }

    private fun sanitizeVerseText(verse: String): String {
        return verse
            .replace("/", "، ")
            .replace("\n", "، ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private suspend fun playSingleVerseSuspending(
        turnId: Int,
        verse: String,
        voiceGender: VoiceGender,
        keepPlayingAllFlag: Boolean
    ) {
        val cleanVerse = sanitizeVerseText(verse)
        if (cleanVerse.isBlank()) return

        ensureLocalTtsInitialized()
        val cacheKey = "${voiceGender.name}:$cleanVerse"

        // 1. Instant cached clip if already synthesized
        val cachedClip = synchronized(audioCache) { audioCache[cacheKey] }
        if (cachedClip != null) {
            markSpeaking(turnId, keepPlayingAllFlag)
            playClip(cachedClip)
            return
        }

        // 2. Instant offline on-device Persian TTS (0ms network delay, speaks only pure verse!)
        if (localTtsReady && localPersianSupported) {
            markSpeaking(turnId, keepPlayingAllFlag)
            speakWithAndroidTts(cleanVerse, voiceGender)
            return
        }

        // 3. Fast cloud Gemini TTS when online (sending ONLY the pure verse text, ZERO instructions)
        if (connectivityHelper.isOnline()) {
            val synthesized = synthesizeWithGeminiTts(cleanVerse, voiceGender)
            if (synthesized != null) {
                synchronized(audioCache) { audioCache[cacheKey] = synthesized }
                markSpeaking(turnId, keepPlayingAllFlag)
                playClip(synthesized)
                return
            }
        }

        // 4. Final fallback to Android local TTS if available
        if (localTtsReady) {
            markSpeaking(turnId, keepPlayingAllFlag)
            speakWithAndroidTts(cleanVerse, voiceGender)
        } else {
            throw IllegalStateException("موتور خوانش صوتی فارسی در این دستگاه در دسترس نیست.")
        }
    }

    private fun markSpeaking(turnId: Int, keepPlayingAllFlag: Boolean) {
        _playbackState.update {
            TtsPlaybackState(
                speakingTurnId = turnId,
                loadingTurnId = null,
                isPlayingAll = keepPlayingAllFlag,
                error = null
            )
        }
    }

    @OptIn(PublicPreviewAPI::class)
    private suspend fun synthesizeWithGeminiTts(
        pureVerseText: String,
        voiceGender: VoiceGender
    ): CachedAudioClip? {
        val voiceName = when (voiceGender) {
            VoiceGender.FEMALE -> FEMALE_VOICE_NAME
            VoiceGender.MALE -> MALE_VOICE_NAME
        }

        for (modelName in GEMINI_TTS_MODELS) {
            try {
                val model = Firebase.ai.generativeModel(
                    modelName = modelName,
                    generationConfig = generationConfig {
                        responseModalities = listOf(ResponseModality.AUDIO)
                        speechConfig = SpeechConfig(voice = Voice(voiceName))
                    }
                )
                // Send strictly the poem text without any spoken instructions
                val response = withTimeout(TTS_SYNTHESIS_TIMEOUT_MS) {
                    model.generateContent(pureVerseText)
                }
                val audioPart = response.inlineDataParts.firstOrNull { part ->
                    part.mimeType.startsWith("audio/", ignoreCase = true) && part.inlineData.isNotEmpty()
                }
                if (audioPart != null) {
                    return CachedAudioClip(
                        bytes = audioPart.inlineData,
                        mimeType = audioPart.mimeType
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Gemini TTS model $modelName failed; trying fallback", e)
            }
        }
        return null
    }

    private suspend fun playClip(clip: CachedAudioClip) = withContext(Dispatchers.IO) {
        val mime = clip.mimeType.lowercase(Locale.ROOT)
        when {
            mime.contains("wav") || isRiffWav(clip.bytes) -> {
                val parsed = parseWav(clip.bytes)
                if (parsed != null) {
                    playPcmWithAudioTrack(parsed.pcmData, parsed.sampleRate, parsed.channels)
                } else {
                    playEncodedWithMediaPlayer(clip.bytes, "wav")
                }
            }
            mime.contains("l16") || mime.contains("pcm") -> {
                val sampleRate = parseRateFromMime(mime) ?: DEFAULT_SAMPLE_RATE
                val bigEndian = mime.contains("l16") && !mime.contains("little")
                val pcmLe = if (bigEndian) swapEndian16(clip.bytes) else clip.bytes
                playPcmWithAudioTrack(pcmLe, sampleRate, 1)
            }
            else -> {
                val ext = when {
                    mime.contains("mp3") || mime.contains("mpeg") -> "mp3"
                    mime.contains("ogg") || mime.contains("opus") -> "ogg"
                    mime.contains("aac") -> "aac"
                    else -> "wav"
                }
                playEncodedWithMediaPlayer(clip.bytes, ext)
            }
        }
    }

    private suspend fun playPcmWithAudioTrack(
        pcmBytes: ByteArray,
        sampleRate: Int,
        channels: Int
    ) = withContext(Dispatchers.IO) {
        if (pcmBytes.isEmpty()) return@withContext
        val channelConfig = if (channels >= 2) {
            AudioFormat.CHANNEL_OUT_STEREO
        } else {
            AudioFormat.CHANNEL_OUT_MONO
        }
        val minBuffer = AudioTrack.getMinBufferSize(
            sampleRate,
            channelConfig,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(channelConfig)
                    .build()
            )
            .setBufferSizeInBytes(minBuffer)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        activeAudioTrack = audioTrack
        try {
            audioTrack.play()
            var offset = 0
            val chunkSize = minBuffer.coerceAtMost(8192)
            while (offset < pcmBytes.size) {
                currentCoroutineContext().ensureActive()
                val toWrite = minOf(chunkSize, pcmBytes.size - offset)
                val written = audioTrack.write(pcmBytes, offset, toWrite)
                if (written <= 0) break
                offset += written
            }
            val estimatedRemainingMs = ((minBuffer.toLong() * 1000L) / (sampleRate * channels * 2L)).coerceIn(80L, 400L)
            kotlinx.coroutines.delay(estimatedRemainingMs)
        } finally {
            try {
                if (audioTrack.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    audioTrack.stop()
                }
                audioTrack.release()
            } catch (_: Exception) {
            }
            if (activeAudioTrack === audioTrack) {
                activeAudioTrack = null
            }
        }
    }

    private suspend fun playEncodedWithMediaPlayer(bytes: ByteArray, ext: String) {
        val tempFile = withContext(Dispatchers.IO) {
            File.createTempFile("tts_", ".$ext", appContext.cacheDir).apply {
                writeBytes(bytes)
            }
        }
        try {
            suspendCancellableCoroutine<Unit> { cont ->
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    setDataSource(tempFile.absolutePath)
                    setOnCompletionListener {
                        if (cont.isActive) cont.resume(Unit)
                    }
                    setOnErrorListener { _, what, extra ->
                        Log.w(TAG, "MediaPlayer error what=$what extra=$extra")
                        if (cont.isActive) cont.resume(Unit)
                        true
                    }
                    prepare()
                    start()
                }
                activeMediaPlayer = player
                cont.invokeOnCancellation {
                    try {
                        if (player.isPlaying) player.stop()
                        player.release()
                    } catch (_: Exception) {
                    }
                    if (activeMediaPlayer === player) {
                        activeMediaPlayer = null
                    }
                }
            }
        } finally {
            withContext(Dispatchers.IO) {
                tempFile.delete()
            }
        }
    }

    private suspend fun speakWithAndroidTts(pureVerseText: String, voiceGender: VoiceGender) {
        val tts = localTts ?: return
        applyAndroidVoicePreference(tts, voiceGender)

        val utteranceId = UUID.randomUUID().toString()
        suspendCancellableCoroutine<Unit> { cont ->
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) {
                    if (id == utteranceId && cont.isActive) cont.resume(Unit)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == utteranceId && cont.isActive) cont.resume(Unit)
                }

                override fun onError(id: String?, errorCode: Int) {
                    if (id == utteranceId && cont.isActive) cont.resume(Unit)
                }
            })
            val params = Bundle()
            tts.speak(pureVerseText, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
            cont.invokeOnCancellation {
                try {
                    tts.stop()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun applyAndroidVoicePreference(tts: TextToSpeech, voiceGender: VoiceGender) {
        try {
            val faVoices = tts.voices
                ?.filter { it.locale?.language?.equals("fa", ignoreCase = true) == true && !it.isNetworkConnectionRequired }
                .orEmpty()
            if (faVoices.isNotEmpty()) {
                val preferred = when (voiceGender) {
                    VoiceGender.FEMALE -> faVoices.firstOrNull {
                        val n = it.name.lowercase(Locale.ROOT)
                        "female" in n || "woman" in n || "f0" in n || "fab" in n || "irf" in n
                    } ?: faVoices.first()
                    VoiceGender.MALE -> faVoices.firstOrNull {
                        val n = it.name.lowercase(Locale.ROOT)
                        "male" in n && "female" !in n || "man" in n || "m0" in n || "irm" in n
                    } ?: faVoices.last()
                }
                tts.voice = preferred
            }
        } catch (_: Exception) {
        }
        val pitch = when (voiceGender) {
            VoiceGender.FEMALE -> 1.18f
            VoiceGender.MALE -> 0.78f
        }
        tts.setPitch(pitch)
        tts.setSpeechRate(0.95f)
    }

    private suspend fun ensureLocalTtsInitialized(): Boolean {
        if (localTts != null && localTtsReady) return true
        return suspendCancellableCoroutine { cont ->
            var engine: TextToSpeech? = null
            engine = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val faLocale = Locale.forLanguageTag("fa-IR")
                    val res = engine?.setLanguage(faLocale) ?: TextToSpeech.LANG_NOT_SUPPORTED
                    localPersianSupported = res >= TextToSpeech.LANG_AVAILABLE
                    if (!localPersianSupported) {
                        engine?.language = Locale.getDefault()
                    }
                    localTtsReady = true
                    localTts = engine
                    if (cont.isActive) cont.resume(true)
                } else {
                    localTtsReady = false
                    localPersianSupported = false
                    if (cont.isActive) cont.resume(false)
                }
            }
        }
    }

    fun release() {
        stopInternal()
        try {
            localTts?.shutdown()
        } catch (_: Exception) {
        } finally {
            localTts = null
            localTtsReady = false
            localPersianSupported = false
        }
        scope.cancel()
    }

    private fun parseRateFromMime(mime: String): Int? {
        val match = Regex("rate=(\\d+)").find(mime) ?: return null
        return match.groupValues[1].toIntOrNull()?.takeIf { it in 8000..48000 }
    }

    private fun isRiffWav(bytes: ByteArray): Boolean {
        return bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
    }

    private data class WavData(val sampleRate: Int, val channels: Int, val pcmData: ByteArray)

    private fun parseWav(bytes: ByteArray): WavData? {
        if (!isRiffWav(bytes) || bytes.size < 44) return null
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var offset = 12
        var channels = 1
        var sampleRate = DEFAULT_SAMPLE_RATE
        while (offset + 8 <= bytes.size) {
            val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
            val chunkSize = buffer.getInt(offset + 4)
            val dataStart = offset + 8
            if (chunkSize < 0 || dataStart + chunkSize > bytes.size) break
            when (chunkId) {
                "fmt " -> if (chunkSize >= 16) {
                    channels = buffer.getShort(dataStart + 2).toInt().coerceAtLeast(1)
                    sampleRate = buffer.getInt(dataStart + 4).takeIf { it in 8000..48000 } ?: DEFAULT_SAMPLE_RATE
                }
                "data" -> {
                    return WavData(
                        sampleRate = sampleRate,
                        channels = channels,
                        pcmData = bytes.copyOfRange(dataStart, dataStart + chunkSize)
                    )
                }
            }
            offset = dataStart + chunkSize + (chunkSize and 1)
        }
        return null
    }

    private fun swapEndian16(bytes: ByteArray): ByteArray {
        val out = ByteArray(bytes.size)
        var i = 0
        while (i + 1 < bytes.size) {
            out[i] = bytes[i + 1]
            out[i + 1] = bytes[i]
            i += 2
        }
        if (i < bytes.size) out[i] = bytes[i]
        return out
    }
}
