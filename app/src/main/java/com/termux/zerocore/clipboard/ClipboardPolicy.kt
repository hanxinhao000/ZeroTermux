package com.termux.zerocore.clipboard

// 历史记录的容量限制都放这里
object ClipboardPolicy {
    const val MAX_COUNT = 1000
    const val MAX_ITEM_BYTES = 256 * 1024
    const val MAX_TOTAL_BYTES = 16 * 1024 * 1024L
    // 一页只拿五十条预览
    const val PAGE_SIZE = 50
    const val PREVIEW_CHARS = 240
    // 后台任务不能无限排队
    const val QUEUE_CAPACITY = 32
    const val DEDUP_WINDOW_MS = 500L

    // 按 UTF-8 算大小，不只看字数
    fun byteSize(value: String): Int? {
        if (value.isEmpty() || value.length > MAX_ITEM_BYTES) return null
        return value.toByteArray(Charsets.UTF_8).size.takeIf { it <= MAX_ITEM_BYTES }
    }

    // 列表只显示一小段内容
    fun preview(value: String): String {
        if (value.length <= PREVIEW_CHARS) return value
        // 截断时别把 Emoji 切成两半
        val end = if (Character.isHighSurrogate(value[PREVIEW_CHARS - 1])) {
            PREVIEW_CHARS - 1
        } else PREVIEW_CHARS
        return value.substring(0, end) + "…"
    }
}
