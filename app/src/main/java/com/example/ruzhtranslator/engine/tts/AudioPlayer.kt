package com.example.ruzhtranslator.engine.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

class AudioPlayer(
    context: Context,
    private val log: DiagnosticLog,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val stopped = AtomicBoolean(false)
    private val trackLock = Any()
    private var activeTrack: AudioTrack? = null
    private var focusRequest: AudioFocusRequest? = null

    suspend fun play(audio: GeneratedAudio, label: String) = withContext(Dispatchers.IO) {
        stop()
        stopped.set(false)

        val minimumBytes = AudioTrack.getMinBufferSize(
            audio.sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_FLOAT,
        )
        check(minimumBytes > 0) { "AudioTrack.getMinBufferSize returned $minimumBytes" }

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setSampleRate(audio.sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(max(minimumBytes, 32 * 1024))
            .build()

        synchronized(trackLock) { activeTrack = track }
        try {
            log.log("[$label] AudioTrack state after construction: ${track.state}")
            check(track.state == AudioTrack.STATE_INITIALIZED) { "AudioTrack is not initialized" }
            requestFocus(attributes, label)
            track.play()
            check(track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                "AudioTrack play state is ${track.playState}, expected PLAYING"
            }

            delay(60)
            logRoute(track.routedDevice, label)

            var totalWritten = 0
            while (totalWritten < audio.samples.size && !stopped.get()) {
                currentCoroutineContext().ensureActive()
                val count = minOf(8192, audio.samples.size - totalWritten)
                val result = track.write(
                    audio.samples,
                    totalWritten,
                    count,
                    AudioTrack.WRITE_BLOCKING,
                )
                if (result <= 0 && stopped.get()) break
                if (stopped.get()) break
                check(result > 0) { "AudioTrack.write returned $result at $totalWritten" }
                totalWritten += result
            }

            log.log("[$label] AudioTrack.write total result: $totalWritten/${audio.samples.size}")
            log.log(
                "[$label] AudioTrack playState=${track.playState}; " +
                    "playbackHeadPosition=${track.playbackHeadPosition}",
            )

            if (!stopped.get()) {
                check(totalWritten == audio.samples.size) { "Not all samples were written" }
                val startWait = System.nanoTime()
                val timeoutNanos = ((audio.samples.size.toDouble() / audio.sampleRate) + 4.0)
                    .times(1_000_000_000.0).toLong()
                while (!stopped.get() && safeGetHeadPosition(track) < audio.samples.size) {
                    currentCoroutineContext().ensureActive()
                    check(System.nanoTime() - startWait < timeoutNanos) {
                        "AudioTrack playback head timeout: ${safeGetHeadPosition(track)}/${audio.samples.size}"
                    }
                    delay(25)
                }
                if (!stopped.get()) {
                    check(safeGetHeadPosition(track) > 0) { "AudioTrack playback head never advanced" }
                    log.log("[$label] Playback verified; final head=${safeGetHeadPosition(track)}")
                } else {
                    log.log("[$label] Playback stopped by user")
                }
            } else {
                log.log("[$label] Playback stopped by user")
            }
        } finally {
            synchronized(trackLock) {
                if (activeTrack === track) {
                    activeTrack = null
                    safeRelease(track)
                }
            }
            abandonFocus()
        }
    }

    fun stop() {
        stopped.set(true)
        synchronized(trackLock) {
            val track = activeTrack
            activeTrack = null
            if (track != null) {
                try {
                    if (track.state == AudioTrack.STATE_INITIALIZED) {
                        if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.pause()
                        track.flush()
                    }
                    log.log("AudioTrack stopped, flushed, and released")
                } catch (error: Throwable) {
                    log.exception("AudioTrack stop warning", error)
                } finally {
                    safeRelease(track)
                }
            }
        }
        abandonFocus()
    }

    fun release() = stop()

    private fun requestFocus(attributes: AudioAttributes, label: String) {
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener { change ->
                    log.log("[$label] audio focus change=$change")
                }
                .build()
            focusRequest = request
            audioManager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                null,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT,
            )
        }
        log.log("[$label] audio focus request result=$result")
        check(result != AudioManager.AUDIOFOCUS_REQUEST_FAILED) { "Audio focus request failed" }
    }

    private fun abandonFocus() {
        val request = focusRequest
        focusRequest = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && request != null) {
            audioManager.abandonAudioFocusRequest(request)
        }
    }

    private fun logRoute(route: AudioDeviceInfo?, label: String) {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).joinToString {
            "${it.productName}(type=${it.type},id=${it.id})"
        }
        log.log("[$label] available audio outputs: $outputs")
        if (route == null) {
            log.log("[$label] selected audio output: routedDevice=null (platform default)")
        } else {
            log.log(
                "[$label] selected audio output: ${route.productName}; " +
                    "type=${route.type}; id=${route.id}; address=${route.address}",
            )
        }
    }

    private fun safeRelease(track: AudioTrack) {
        try {
            track.release()
        } catch (error: Throwable) {
            log.exception("AudioTrack.release failed", error)
        }
    }

    private fun safeGetHeadPosition(track: AudioTrack): Long {
        if (stopped.get()) return Long.MAX_VALUE
        return try {
            val pos = track.playbackHeadPosition.toLong()
            if (stopped.get()) Long.MAX_VALUE else pos
        } catch (_: Throwable) {
            Long.MAX_VALUE
        }
    }
}
