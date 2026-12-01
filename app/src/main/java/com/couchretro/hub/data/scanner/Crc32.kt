package com.couchretro.hub.data.scanner

import java.io.InputStream
import java.util.zip.CRC32

object Crc32 {
    fun calculate(input: InputStream): String {
        val crc = CRC32()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        input.use { stream ->
            var read = stream.read(buffer)
            while (read >= 0) {
                crc.update(buffer, 0, read)
                read = stream.read(buffer)
            }
        }
        return String.format("%08x", crc.value)
    }
}
