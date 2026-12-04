package com.termux.zerocore.clipboard

import java.io.BufferedReader
import java.io.IOException
import java.io.Reader

/** JSON 字符串太长时直接跳过，别先分配巨型 String */
internal class BoundedLegacyJsonReader(source: Reader) : Reader() {
    private val input = if (source is BufferedReader) source else BufferedReader(source)
    private var buffered: String? = null
    private var index = 0
    private val rawLimit = ClipboardPolicy.MAX_ITEM_BYTES + 2

    override fun read(cbuf: CharArray, off: Int, len: Int): Int {
        if (off < 0 || len < 0 || off > cbuf.size - len) throw IndexOutOfBoundsException()
        if (len == 0) return 0
        var count = 0
        while (count < len) {
            val pending = buffered
            if (pending != null) {
                while (count < len && index < pending.length) {
                    cbuf[off + count++] = pending[index++]
                }
                if (index == pending.length) {
                    buffered = null
                    index = 0
                }
                continue
            }
            val ch = input.read()
            if (ch == -1) break
            if (ch != '"'.code) {
                cbuf[off + count++] = ch.toChar()
                continue
            }
            // 先读到字符串结尾，超长就只给解析器一个空串
            val output = StringBuilder().append('"')
            var escaped = false
            var tooLong = false
            while (true) {
                val next = input.read()
                if (next == -1) throw IOException("Incomplete legacy JSON string")
                if (!tooLong) {
                    if (output.length < rawLimit) output.append(next.toChar())
                    else tooLong = true
                }
                if (escaped) {
                    escaped = false
                } else if (next == '\\'.code) {
                    escaped = true
                } else if (next == '"'.code) {
                    break
                }
            }
            buffered = if (tooLong) "\"\"" else output.toString()
        }
        return if (count == 0) -1 else count
    }

    override fun close() = input.close()
}
