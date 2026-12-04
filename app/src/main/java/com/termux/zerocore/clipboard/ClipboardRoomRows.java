package com.termux.zerocore.clipboard;

import androidx.annotation.NonNull;

public final class ClipboardRoomRows {
    private ClipboardRoomRows() {}

    // 列表只装短预览
    public static class Preview {
        public long id;
        @NonNull public String preview;

        public Preview(long id, @NonNull String preview) {
            this.id = id;
            this.preview = preview;
        }
    }

    // 淘汰记录只需要这些字段
    public static class Size {
        public long id;
        public int byteSize;

        public Size(long id, int byteSize) {
            this.id = id;
            this.byteSize = byteSize;
        }
    }
}
