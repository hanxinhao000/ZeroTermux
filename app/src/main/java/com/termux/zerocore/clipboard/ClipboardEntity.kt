package com.termux.zerocore.clipboard

// Kotlin 层用这个传完整记录
data class ClipboardEntity(
    val id: Long = 0,
    val content: String,
    val preview: String,
    val byteSize: Int,
    val createdAt: Long
)

// 列表只拿 ID 和预览
data class ClipboardPreview(val id: Long, val preview: String)

// 用这个记住旧数据是否迁过
data class ClipboardMetadata(val key: String)
