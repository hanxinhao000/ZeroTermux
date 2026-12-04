package com.termux.zerocore.clipboard;

import androidx.room.Database;
import androidx.room.RoomDatabase;

/** Room 注解走 Java，避开 Kotlin 版本冲突 */
@Database(
    entities = {ClipboardRecord.class, ClipboardMigrationMarker.class},
    version = 1,
    // 留一份数据库结构，方便后面升级
    exportSchema = true
)
public abstract class ClipboardRoomDatabase extends RoomDatabase {
    public abstract ClipboardRoomDao clipboardDao();
}
