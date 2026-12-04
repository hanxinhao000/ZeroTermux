package com.termux.zerocore.clipboard

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PushbackReader
import java.io.Reader

/** 旧 XML 太大，得一段段读 */
internal object LegacyClipboardXml {
    const val LARGE_XML_THRESHOLD = 4L * 1024 * 1024
    private val clipTag = Regex("""<string\b[^>]*\bname\s*=\s*["']ClipBoardKey["'][^>]*>""")
    private const val CLOSE = "</string>"

    // 只取旧剪贴板那一段
    fun open(file: File): ClipboardValueReader = ClipboardValueReader(file)

    // 只写到临时文件，原配置先不动
    fun writeWithoutKey(source: File, dest: File): Boolean {
        var removed = false
        FileOutputStream(dest).use { stream ->
            val writer = BufferedWriter(OutputStreamWriter(stream, Charsets.UTF_8))
            BufferedReader(InputStreamReader(FileInputStream(source), Charsets.UTF_8)).use { reader ->
                while (true) {
                    val ch = reader.read()
                    if (ch == -1) break
                    if (ch != '<'.code) {
                        writer.write(ch)
                        continue
                    }
                    val tag = readTag(reader)
                    if (clipTag.matches(tag)) {
                        if (removed) throw IOException("Duplicate legacy clipboard XML key")
                        removed = true
                        skipToClose(reader)
                    } else {
                        writer.write(tag)
                    }
                }
            }
            writer.flush()
            stream.fd.sync()
        }
        return removed
    }

    // 标签太长就停，别无止境地读
    private fun readTag(reader: Reader): String {
        val tag = StringBuilder("<")
        while (tag.length < 4096) {
            val ch = reader.read()
            if (ch == -1) throw IOException("Incomplete XML tag")
            tag.append(ch.toChar())
            if (ch == '>'.code) return tag.toString()
        }
        throw IOException("Oversized XML tag")
    }

    // 一直跳到旧字段的结尾
    private fun skipToClose(reader: Reader) {
        var pos = 0
        while (true) {
            val ch = reader.read()
            if (ch == -1) throw IOException("Unterminated legacy clipboard XML value")
            pos = if (ch == CLOSE[pos].code) pos + 1
                else if (ch == CLOSE[0].code) 1 else 0
            if (pos == CLOSE.length) return
        }
    }

    // 边读 XML 边还原 JSON
    class ClipboardValueReader(file: File) : Reader() {
        private val input = PushbackReader(
            BufferedReader(InputStreamReader(FileInputStream(file), Charsets.UTF_8)), 16
        )
        val found: Boolean
        private var finished = false
        private var pending = -1

        init {
            // 先找旧字段的开头
            var located = false
            while (true) {
                val ch = input.read()
                if (ch == -1) break
                if (ch == '<'.code && clipTag.matches(readTag(input))) {
                    located = true
                    break
                }
            }
            found = located
            finished = !located
        }

        // 每次只还原一个字符
        private fun nextChar(): Int {
            if (pending >= 0) {
                val result = pending
                pending = -1
                return result
            }
            if (finished) return -1
            val ch = input.read()
            if (ch == -1) throw IOException("Unterminated legacy clipboard XML value")
            // 遇到结束标签就停
            if (ch == '<'.code) {
                val close = CharArray(CLOSE.length)
                close[0] = '<'
                for (i in 1 until CLOSE.length) {
                    val next = input.read()
                    if (next == -1) throw IOException("Incomplete legacy XML closing tag")
                    close[i] = next.toChar()
                }
                if (String(close) != CLOSE) throw IOException("Unexpected XML element in legacy text")
                finished = true
                return -1
            }
            // 普通字符直接传过去
            if (ch != '&'.code) return ch
            val name = StringBuilder()
            while (name.length < 16) {
                val next = input.read()
                if (next == -1) throw IOException("Unterminated XML entity")
                if (next == ';'.code) break
                name.append(next.toChar())
            }
            if (name.length == 16) throw IOException("Oversized XML entity")
            val entity = name.toString()
            // 把 XML 转义字符换回来
            val cp = when (entity) {
                "amp" -> '&'.code
                "quot" -> '"'.code
                "lt" -> '<'.code
                "gt" -> '>'.code
                "apos" -> '\''.code
                else -> when {
                    entity.startsWith("#x", true) -> entity.substring(2).toInt(16)
                    entity.startsWith("#") -> entity.substring(1).toInt()
                    else -> throw IOException("Unsupported XML entity")
                }
            }
            if (!Character.isValidCodePoint(cp)) throw IOException("Invalid XML code point")
            // Emoji 这类字符要处理代理对
            if (cp > 0xffff) {
                val pair = Character.toChars(cp)
                pending = pair[1].code
                return pair[0].code
            }
            return cp
        }

        // 按需填缓冲区，不拼大字符串
        override fun read(cbuf: CharArray, off: Int, len: Int): Int {
            if (off < 0 || len < 0 || off > cbuf.size - len) throw IndexOutOfBoundsException()
            if (len == 0) return 0
            var count = 0
            while (count < len) {
                val next = nextChar()
                if (next < 0) break
                cbuf[off + count++] = next.toChar()
            }
            return if (count == 0) -1 else count
        }

        override fun close() = input.close()
    }
}
