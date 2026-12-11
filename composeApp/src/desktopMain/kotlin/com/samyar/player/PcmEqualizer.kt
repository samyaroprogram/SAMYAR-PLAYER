package com.samyar.player

import javax.sound.sampled.AudioFormat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Lightweight 5-band peaking EQ and signal-only visualizer for signed 16-bit PCM. */
internal class PcmEqualizer {
    private val frequencies = doubleArrayOf(60.0, 250.0, 1000.0, 4000.0, 10000.0)
    private val gains = FloatArray(frequencies.size)
    private var sampleRate = 0.0
    private var channels = 0
    private var filters = emptyArray<Array<Biquad>>()

    @Synchronized
    fun gainsDb(): List<Float> = gains.toList()

    @Synchronized
    fun setGain(index: Int, gainDb: Float) {
        if (index !in gains.indices) return
        gains[index] = gainDb.coerceIn(-12f, 12f)
        configure(sampleRate, channels)
    }

    @Synchronized
    fun process(data: ByteArray, length: Int, format: AudioFormat, enabled: Boolean): List<Float> {
        if (format.sampleSizeInBits != 16 || format.encoding != AudioFormat.Encoding.PCM_SIGNED || format.isBigEndian) {
            return List(24) { 0f }
        }
        val channelCount = format.channels.coerceAtLeast(1)
        if (sampleRate != format.sampleRate.toDouble() || channels != channelCount) {
            configure(format.sampleRate.toDouble(), channelCount)
        }
        val sampleCount = (length / 2).coerceAtLeast(1)
        val applyFilters = enabled && filters.size == frequencies.size && filters.all { it.size == channelCount }
        val bucketEnergy = DoubleArray(24)
        val bucketCount = IntArray(24)
        var sampleIndex = 0
        var offset = 0
        while (offset + 1 < length) {
            val raw = ((data[offset + 1].toInt() shl 8) or (data[offset].toInt() and 0xFF)).toShort().toDouble()
            val channel = (sampleIndex % channelCount).coerceIn(0, channelCount - 1)
            var value = raw
            if (applyFilters) {
                for (band in frequencies.indices) value = filters[band][channel].process(value)
            }
            val output = value.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            data[offset] = (output and 0xFF).toByte()
            data[offset + 1] = ((output shr 8) and 0xFF).toByte()

            val bucket = (sampleIndex * 24 / sampleCount).coerceIn(0, 23)
            val normalized = raw / 32768.0
            bucketEnergy[bucket] += normalized * normalized
            bucketCount[bucket]++
            sampleIndex++
            offset += 2
        }
        return List(24) { i ->
            if (bucketCount[i] == 0) 0f else sqrt(bucketEnergy[i] / bucketCount[i]).toFloat().coerceIn(0f, 1f)
        }
    }

    private fun configure(rate: Double, channelCount: Int) {
        if (rate <= 0.0 || channelCount <= 0) return
        sampleRate = rate
        channels = channelCount
        filters = Array(frequencies.size) { band ->
            Array(channelCount) { Biquad(frequencies[band], gains[band].toDouble(), rate) }
        }
    }

    private class Biquad(frequency: Double, gainDb: Double, rate: Double) {
        private val b0: Double
        private val b1: Double
        private val b2: Double
        private val a1: Double
        private val a2: Double
        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        init {
            val f = frequency.coerceAtMost(rate * 0.42)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * f / rate
            val alpha = sin(w0) / (2.0 * 1.25)
            val cosine = cos(w0)
            val a0 = 1.0 + alpha / a
            b0 = (1.0 + alpha * a) / a0
            b1 = (-2.0 * cosine) / a0
            b2 = (1.0 - alpha * a) / a0
            a1 = (-2.0 * cosine) / a0
            a2 = (1.0 - alpha / a) / a0
        }

        fun process(input: Double): Double {
            val output = b0 * input + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = input
            y2 = y1
            y1 = output
            return output
        }
    }
}
