package com.lena.study.core

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * 零外部音频依赖的轻量五声音阶合成音效（纯原生 AudioTrack PCM）：
 * - 预缓存 PCM 音色避免重复 sin/exp 合成；
 * - 硬限并发 AudioTrack <= 3 + 40 ms 去抖 + 可取消 delay，杜绝高频连点突破 Android 32 条 AudioTrack 上限。
 */
class SfxManager {
    enum class Kind { TAP, GOOD, BAD, COMBO, WIN }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sampleRate = 22050
    private val pentatonic = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.00, 1046.50)
    private val trackPermits = Semaphore(permits = 3)
    private val lastPlayAt = AtomicLong(0L)
    private val pcmCache = ConcurrentHashMap<String, Pair<ShortArray, Long>>()

    fun play(kind: Kind, enabled: Boolean, streak: Int = 0) {
        if (!enabled) return
        val now = SystemClock.uptimeMillis()
        val prev = lastPlayAt.get()
        if (kind != Kind.WIN && now - prev < 40L) return
        if (!lastPlayAt.compareAndSet(prev, now) && kind != Kind.WIN) return
        if (!trackPermits.tryAcquire()) return

        scope.launch {
            try {
                val (key, notes) = when (kind) {
                    Kind.TAP -> "tap" to listOf(420.0 to 35)
                    Kind.GOOD -> {
                        val idx = streak.coerceIn(0, pentatonic.lastIndex)
                        "good_$idx" to listOf(pentatonic[idx] to 80)
                    }
                    Kind.COMBO -> {
                        val idx = streak.coerceIn(0, pentatonic.lastIndex - 1)
                        val base = pentatonic[idx]
                        "combo_$idx" to listOf(base to 70, (base * 1.25) to 110)
                    }
                    Kind.BAD -> "bad" to listOf(230.0 to 75, 185.0 to 110)
                    Kind.WIN -> "win" to listOf(523.25 to 75, 659.25 to 75, 783.99 to 80, 1046.50 to 150)
                }
                val (pcm, durationMs) = pcmCache.getOrPut(key) { synthesize(notes) }
                playPcm(pcm, durationMs)
            } catch (_: Throwable) {
                // 静默忽略音频设备瞬时不可用
            } finally {
                trackPermits.release()
            }
        }
    }

    fun release() {
        scope.cancel()
        pcmCache.clear()
    }

    private fun synthesize(notes: List<Pair<Double, Int>>): Pair<ShortArray, Long> {
        val totalSamples = notes.sumOf { (_, ms) -> (sampleRate * ms) / 1000 }
        val durationMs = notes.sumOf { it.second }.toLong()
        if (totalSamples <= 0) return ShortArray(0) to 0L
        val pcm = ShortArray(totalSamples)
        var offset = 0
        for ((freq, ms) in notes) {
            val count = (sampleRate * ms) / 1000
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val attack = (i.toDouble() / (sampleRate * 0.006)).coerceAtMost(1.0)
                val decay = exp(-t * 14.0)
                val sample = sin(2.0 * PI * freq * t) * 0.24 * attack * decay
                pcm[offset + i] = (sample * Short.MAX_VALUE)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            offset += count
        }
        return pcm to durationMs
    }

    private suspend fun playPcm(pcm: ShortArray, durationMs: Long) {
        if (pcm.isEmpty()) return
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
            delay(durationMs + 40L)
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }
}
