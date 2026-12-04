package com.termux.zerocore.clipboard;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

// 单独记一下迁移有没有做过
@Entity(tableName = "clipboard_metadata")
public final class ClipboardMigrationMarker {
    @PrimaryKey
    @NonNull
    public String key;

    public ClipboardMigrationMarker(@NonNull String key) {
        this.key = key;
    }
}
