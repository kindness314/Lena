package com.lena.study.core

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * 零外部音频依赖的轻量五声音阶合成音效（纯原生 AudioTrack PCM），
 * 让设置页「游戏音效」开关真正生效，清脆柔和不刺耳。
 */
class SfxManager {
    enum class Kind { TAP, GOOD, BAD, COMBO, WIN }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sampleRate = 22050
    private val pentatonic = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.00, 1046.50)

    fun play(kind: Kind, enabled: Boolean, streak: Int = 0) {
        if (!enabled) return
        scope.launch {
            runCatching {
                when (kind) {
                    Kind.TAP -> emitNotes(listOf(420.0 to 35))
                    Kind.GOOD -> {
                        val idx = streak.coerceIn(0, pentatonic.lastIndex)
                        emitNotes(listOf(pentatonic[idx] to 80))
                    }
                    Kind.COMBO -> {
                        val base = pentatonic[streak.coerceIn(0, pentatonic.lastIndex - 1)]
                        emitNotes(listOf(base to 70, (base * 1.25) to 110))
                    }
                    Kind.BAD -> emitNotes(listOf(230.0 to 75, 185.0 to 110))
                    Kind.WIN -> emitNotes(listOf(523.25 to 75, 659.25 to 75, 783.99 to 80, 1046.50 to 150))
                }
            }
        }
    }

    fun release() {
        scope.cancel()
    }

    private fun emitNotes(notes: List<Pair<Double, Int>>) {
        val totalSamples = notes.sumOf { (_, ms) -> (sampleRate * ms) / 1000 }
        if (totalSamples <= 0) return
        val pcm = ShortArray(totalSamples)
        var offset = 0
        for ((freq, ms) in notes) {
            val count = (sampleRate * ms) / 1000
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val attack = (i.toDouble() / (sampleRate * 0.006)).coerceAtMost(1.0)
                val decay = exp(-t * 14.0)
                val sample = sin(2.0 * PI * freq * t) * 0.24 * attack * decay
                pcm[offset + i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            offset += count
        }

        val byteCount = pcm.size * 2
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(byteCount)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(minBuf)
            .build()

        try {
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep(notes.sumOf { it.second }.toLong() + 40L)
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }
}
