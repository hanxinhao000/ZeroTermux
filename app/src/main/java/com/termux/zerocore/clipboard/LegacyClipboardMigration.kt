package com.termux.zerocore.clipboard

import android.content.Context
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.StringReader
import java.io.Reader
import java.io.File
import java.io.BufferedReader
import java.io.IOException

internal object LegacyClipboardMigration {
    private const val PREFS = "xinhao"
    private const val KEY = "ClipBoardKey"
    private const val MARKER = "legacy_clipboard_v1"

    // 旧版配置文件就在这里
    private fun prefsFile(context: Context): File =
        File(context.applicationInfo.dataDir, "shared_prefs/xinhao.xml")

    // 先导入暂存的大历史，再走普通偏好配置
    fun migrate(context: Context, database: ClipboardDatabase): Boolean {
        val dao = database.clipboardDao()
        val file = prefsFile(context)
        val backup = File(file.path + ".bak")
        // 拆分还没成功，就别再让偏好系统加载大文件
        if (file.length() > LegacyClipboardXml.LARGE_XML_THRESHOLD ||
            backup.length() > LegacyClipboardXml.LARGE_XML_THRESHOLD) {
            throw IOException("Legacy preferences require startup preparation")
        }
        val staged = LegacyClipboardStartup.pendingFile(context)
        if (staged.exists()) {
            database.runInTransaction {
                if (!dao.hasMarker(MARKER)) {
                    LegacyClipboardXml.open(staged).use { reader ->
                        if (!reader.found) throw IOException("Legacy clipboard field missing")
                        readEntries(reader) { dao.insert(it) }
                    }
                    dao.mark(ClipboardMetadata(MARKER))
                }
            }
            // 数据与标记一起提交后，才删暂存文件
            return staged.delete()
        }
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        database.runInTransaction {
            if (!dao.hasMarker(MARKER)) {
                val raw = preferences.getString(KEY, null)
                if (!raw.isNullOrEmpty() && raw != "def") {
                    readEntries(raw) { dao.insert(it) }
                }
                dao.mark(ClipboardMetadata(MARKER))
            }
        }
        return !preferences.contains(KEY) || preferences.edit().remove(KEY).commit()
    }

    // 旧记录本来就是新的在前，ID 也按这个排
    // 小段 JSON 也走这套解析
    internal fun readEntries(raw: String, insert: (ClipboardEntity) -> Unit) =
        readEntries(StringReader(raw), insert)

    // 一条条读，不先攒成大列表
    internal fun readEntries(source: Reader, insert: (ClipboardEntity) -> Unit) {
        var count = 0
        var bytes = 0L
        // 先识别旧版清空哨兵，再把每条字符串限制在小缓冲区
        val buffered = if (source is BufferedReader) source else BufferedReader(source)
        buffered.mark(32)
        val prefix = CharArray(32)
        val countPrefix = buffered.read(prefix)
        buffered.reset()
        if (countPrefix >= 0 && String(prefix, 0, countPrefix).trim() == "def") return
        JsonReader(BoundedLegacyJsonReader(buffered)).use { reader ->
            reader.beginObject()
            while (reader.hasNext()) {
                // 只找 data，别的字段跳过
                if (reader.nextName() != "data" || reader.peek() == JsonToken.NULL) {
                    reader.skipValue()
                    continue
                }
                reader.beginObject()
                while (reader.hasNext()) {
                    // 历史都装在 list 里
                    if (reader.nextName() != "list" || reader.peek() == JsonToken.NULL) {
                        reader.skipValue()
                        continue
                    }
                    reader.beginArray()
                    while (reader.hasNext()) {
                        // 条数或容量满了就跳过
                        if (count >= ClipboardPolicy.MAX_COUNT || bytes >= ClipboardPolicy.MAX_TOTAL_BYTES ||
                            reader.peek() != JsonToken.BEGIN_OBJECT) {
                            reader.skipValue()
                            continue
                        }
                        // 旧记录的 name 就是正文
                        var content: String? = null
                        reader.beginObject()
                        while (reader.hasNext()) {
                            if (reader.nextName() == "name" && reader.peek() == JsonToken.STRING) {
                                content = reader.nextString()
                            } else {
                                reader.skipValue()
                            }
                        }
                        reader.endObject()
                        val value = content ?: continue
                        val size = ClipboardPolicy.byteSize(value) ?: continue
                        // 放不下这条，就不硬塞
                        if (bytes + size > ClipboardPolicy.MAX_TOTAL_BYTES) {
                            bytes = ClipboardPolicy.MAX_TOTAL_BYTES
                            continue
                        }
                        count++
                        bytes += size
                        // 给旧记录排好 ID，后面新复制会更靠前
                        insert(ClipboardEntity(ClipboardPolicy.MAX_COUNT.toLong() - count + 1, value,
                            ClipboardPolicy.preview(value), size, 0))
                    }
                    reader.endArray()
                }
                reader.endObject()
            }
            reader.endObject()
            check(reader.peek() == JsonToken.END_DOCUMENT)
        }
    }

    // 数据库已清空就算成功，旧文件清理失败可以重试
    fun discard(context: Context, database: ClipboardDatabase): Boolean {
        val dao = database.clipboardDao()
        database.runInTransaction {
            dao.clear()
            if (!dao.hasMarker(MARKER)) dao.mark(ClipboardMetadata(MARKER))
        }
        val file = prefsFile(context)
        if (file.length() > LegacyClipboardXml.LARGE_XML_THRESHOLD ||
            File(file.path + ".bak").length() > LegacyClipboardXml.LARGE_XML_THRESHOLD) return false
        val staged = LegacyClipboardStartup.pendingFile(context)
        if (staged.exists() && !staged.delete()) return false
        // 这里的 xinhao 已经去掉大字段，可以安全交回系统管理
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY).commit()
    }
}
