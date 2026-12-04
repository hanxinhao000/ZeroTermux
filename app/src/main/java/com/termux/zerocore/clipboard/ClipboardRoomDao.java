package com.termux.zerocore.clipboard;

import androidx.annotation.Nullable;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import java.util.List;

// SQL 都集中写在这里
@Dao
public interface ClipboardRoomDao {
    @Insert
    long insert(ClipboardRecord entry);

    // 第一页只取预览，不搬全文
    @Query("SELECT id, preview FROM clipboard_history ORDER BY id DESC LIMIT :limit")
    List<ClipboardRoomRows.Preview> firstPage(int limit);

    // 翻页用 ID 定位，少扫数据
    @Query("SELECT id, preview FROM clipboard_history WHERE id < :before ORDER BY id DESC LIMIT :limit")
    List<ClipboardRoomRows.Preview> nextPage(long before, int limit);

    // 点中哪条才取哪条全文
    @Nullable
    @Query("SELECT content FROM clipboard_history WHERE id = :id")
    String content(long id);

    @Query("DELETE FROM clipboard_history WHERE id = :id")
    int delete(long id);

    @Query("DELETE FROM clipboard_history")
    void clear();

    @Query("SELECT COUNT(*) FROM clipboard_history")
    int count();

    // 空表也返回零字节
    @Query("SELECT COALESCE(SUM(byteSize), 0) FROM clipboard_history")
    long totalBytes();

    // 找最旧记录，超限时删它
    @Nullable
    @Query("SELECT id, byteSize FROM clipboard_history ORDER BY id ASC LIMIT 1")
    ClipboardRoomRows.Size oldest();

    // 迁移标记用来防止重复导入
    @Query("SELECT EXISTS(SELECT 1 FROM clipboard_metadata WHERE `key` = :key)")
    boolean hasMarker(String key);

    @Insert
    void mark(ClipboardMigrationMarker marker);
}
