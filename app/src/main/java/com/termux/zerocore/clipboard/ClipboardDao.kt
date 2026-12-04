package com.termux.zerocore.clipboard

/** Kotlin 继续用老接口，底下交给 Java DAO */
class ClipboardDao(private val room: ClipboardRoomDao) {
    // 插入时换成 Room 认识的实体
    fun insert(entry: ClipboardEntity): Long =
        room.insert(ClipboardRecord(entry.id, entry.content, entry.preview, entry.byteSize, entry.createdAt))

    // 第一页从最新记录开始
    fun firstPage(limit: Int): List<ClipboardPreview> =
        room.firstPage(limit).map { ClipboardPreview(it.id, it.preview) }

    // 只拿比上一页更旧的记录
    fun nextPage(before: Long, limit: Int): List<ClipboardPreview> =
        room.nextPage(before, limit).map { ClipboardPreview(it.id, it.preview) }

    // 全文按 ID 单独查
    fun content(id: Long): String? = room.content(id)
    fun delete(id: Long): Int = room.delete(id)
    fun clear() = room.clear()
    fun count(): Int = room.count()
    fun totalBytes(): Long = room.totalBytes()
    // 淘汰时只要最旧记录的大小
    fun oldest(): ClipboardSize? = room.oldest()?.let { ClipboardSize(it.id, it.byteSize) }
    // 查一下迁移标记在不在
    fun hasMarker(key: String): Boolean = room.hasMarker(key)
    fun mark(marker: ClipboardMetadata) = room.mark(ClipboardMigrationMarker(marker.key))
}

data class ClipboardSize(val id: Long, val byteSize: Int)
