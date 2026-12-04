package com.termux.zerocore.clipboard;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** Room 2.6.1 读不了新 Kotlin 元数据，这里用 Java */
@Entity(tableName = "clipboard_history")
public final class ClipboardRecord {
    // 新记录的 ID 由数据库自己加
    @PrimaryKey(autoGenerate = true)
    public long id;

    // 正文要保留，别只存预览
    @NonNull
    public String content;

    // 列表直接查这段短文本
    @NonNull
    public String preview;

    // 存好字节数，淘汰时不用重算
    public int byteSize;
    public long createdAt;

    public ClipboardRecord(long id, @NonNull String content, @NonNull String preview,
                           int byteSize, long createdAt) {
        this.id = id;
        this.content = content;
        this.preview = preview;
        this.byteSize = byteSize;
        this.createdAt = createdAt;
    }
}
