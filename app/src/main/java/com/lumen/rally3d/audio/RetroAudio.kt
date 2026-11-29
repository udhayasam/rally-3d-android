package com.lumen.rally3d.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.sin
import kotlin.random.Random

class RetroAudio {
    @Volatile
    var enabled: Boolean = true

    @Volatile
    var activeEngine: Boolean = false

    @Volatile
    var rpmNorm: Float = 0.2f

    @Volatile
    var drifting: Boolean = false

    @Volatile
    private var beepFreq: Float = 0f

    @Volatile
    private var beepTimer: Float = 0f

    @Volatile
    private var crashTimer: Float = 0f

    private var thread: Thread? = null

    @Volatile
    private var running = false

    fun start() {
        if (running) return
        running = true
        thread = Thread({
            val sampleRate = 22050
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(1024)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            val chunkSize = 512
            val pcm = ShortArray(chunkSize)
            val rng = Random(123)
            var phase1 = 0.0
            var phase2 = 0.0
            var beepPhase = 0.0

            try {
                track.play()
                val dtChunk = chunkSize.toFloat() / sampleRate
                while (running) {
                    if (!enabled) {
                        pcm.fill(0)
                        track.write(pcm, 0, pcm.size)
                        continue
                    }

                    val engineHz = 48.0 + rpmNorm.coerceIn(0.15f, 1.0f) * 145.0
                    val step1 = engineHz / sampleRate
                    val step2 = (engineHz * 2.02) / sampleRate
                    val beepStep = beepFreq / sampleRate

                    val playEngine = activeEngine
                    val playDrift = activeEngine && drifting
                    val playBeep = beepTimer > 0f
                    val playCrash = crashTimer > 0f

                    for (i in 0 until chunkSize) {
                        var sample = 0.0
                        if (playEngine) {
                            phase1 = (phase1 + step1) % 1.0
                            phase2 = (phase2 + step2) % 1.0
                            val saw1 = phase1 * 2.0 - 1.0
                            val tri2 = kotlin.math.abs(phase2 * 4.0 - 2.0) - 1.0
                            sample += (saw1 * 0.55 + tri2 * 0.45) * 0.18
                        }
                        if (playDrift) {
                            sample += (rng.nextDouble() * 2.0 - 1.0) * 0.10
                        }
                        if (playCrash) {
                            sample += (rng.nextDouble() * 2.0 - 1.0) * 0.34
                        }
                        if (playBeep && beepFreq > 10f) {
                            beepPhase = (beepPhase + beepStep) % 1.0
                            val sq = if (beepPhase < 0.5) 1.0 else -1.0
                            sample += sq * 0.22
                        }
                        pcm[i] = (sample.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
                    }

                    if (beepTimer > 0f) beepTimer = (beepTimer - dtChunk).coerceAtLeast(0f)
                    if (crashTimer > 0f) crashTimer = (crashTimer - dtChunk).coerceAtLeast(0f)

                    track.write(pcm, 0, pcm.size)
                }
            } catch (_: Throwable) {
            } finally {
                runCatching {
                    track.stop()
                    track.release()
                }
            }
        }, "RallyRetroAudio").apply {
            isDaemon = true
            start()
        }
    }

    fun triggerCountdownBeep(sec: Int) {
        if (!enabled) return
        beepFreq = if (sec <= 0) 980f else 520f
        beepTimer = if (sec <= 0) 0.35f else 0.14f
    }

    fun triggerLapChime() {
        if (!enabled) return
        beepFreq = 784f
        beepTimer = 0.22f
    }

    fun triggerCollision() {
        if (!enabled) return
        crashTimer = 0.16f
    }

    fun stop() {
        running = false
        thread?.interrupt()
        thread = null
    }
}
