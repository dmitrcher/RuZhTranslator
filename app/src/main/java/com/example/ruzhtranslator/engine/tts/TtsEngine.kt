package com.example.ruzhtranslator.engine.tts

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.PcmChunk
import com.example.ruzhtranslator.core.model.TtsRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

interface TtsEngine {
    val id: String
    val displayName: String
    val isOffline: Boolean

    fun supports(language: Language): Boolean
    suspend fun prepare(language: Language): Result<Unit>
    fun synthesize(request: TtsRequest): Flow<PcmChunk>
    suspend fun stop()
    fun release()
}

class PcmAudioPlayer {
    private var audioTrack: AudioTrack? = null

    suspend fun playChunks(chunks: Flow<PcmChunk>) = withContext(Dispatchers.IO) {
        stop()
        chunks.collect { chunk ->
            if (chunk.data.isEmpty()) return@collect
            var track = audioTrack
            if (track == null || track.sampleRate != chunk.sampleRate) {
                track?.release()
                val channelConfig = if (chunk.channels == 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
                val minBuffer = AudioTrack.getMinBufferSize(chunk.sampleRate, channelConfig, AudioFormat.ENCODING_PCM_16BIT)

                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(chunk.sampleRate)
                            .setChannelMask(channelConfig)
                            .build()
                    )
                    .setBufferSizeInBytes(Math.max(minBuffer, chunk.data.size * 2))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                audioTrack = track
                track.play()
            }
            track.write(chunk.data, 0, chunk.data.size)
        }
    }

    fun stop() {
        try {
            audioTrack?.apply {
                if (playState == AudioTrack.PLAYSTATE_PLAYING) {
                    stop()
                }
                flush()
                release()
            }
        } catch (_: Exception) {
        } finally {
            audioTrack = null
        }
    }
}
