package com.goyo.detector

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** 16bit PCM WAV 읽기·쓰기(테스트와 평가용) */
object Wav {
    data class Audio(val sampleRate: Int, val samples: ShortArray)

    fun read(file: File): Audio {
        val bytes = file.readBytes()
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(String(bytes, 0, 4) == "RIFF" && String(bytes, 8, 4) == "WAVE") { "not a WAV file" }
        var pos = 12
        var sampleRate = 0
        var channels = 1
        var bits = 16
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4)
            val size = bb.getInt(pos + 4)
            val body = pos + 8
            when (id) {
                "fmt " -> {
                    channels = bb.getShort(body + 2).toInt()
                    sampleRate = bb.getInt(body + 4)
                    bits = bb.getShort(body + 14).toInt()
                }
                "data" -> {
                    require(bits == 16) { "only 16-bit PCM" }
                    val frames = size / 2 / channels
                    val out = ShortArray(frames)
                    for (f in 0 until frames) {
                        var acc = 0
                        for (c in 0 until channels) acc += bb.getShort(body + (f * channels + c) * 2)
                        out[f] = (acc / channels).toShort()
                    }
                    return Audio(sampleRate, out)
                }
            }
            pos = body + size + (size and 1)
        }
        error("no data chunk")
    }

    fun write(file: File, sampleRate: Int, samples: ShortArray) {
        val dataSize = samples.size * 2
        val bb = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray()).putInt(36 + dataSize).put("WAVE".toByteArray())
        bb.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(sampleRate).putInt(sampleRate * 2).putShort(2).putShort(16)
        bb.put("data".toByteArray()).putInt(dataSize)
        samples.forEach { bb.putShort(it) }
        file.writeBytes(bb.array())
    }
}
