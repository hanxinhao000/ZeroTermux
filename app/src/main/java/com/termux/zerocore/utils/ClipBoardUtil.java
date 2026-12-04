package com.termux.zerocore.utils;

import com.example.xh_lib.utils.UUtils;
import com.termux.zerocore.clipboard.ClipboardCapture;

// 旧调用方继续用这个入口
public class ClipBoardUtil {
    private static ClipboardCapture capture;

    // 只建一个监听对象
    public void registerClipEvents() {
        if (capture == null) {
            capture = new ClipboardCapture(UUtils.getContext());
        }
        capture.register();
    }

    // 退出时记得取消监听
    public void onDestroy() {
        if (capture != null) {
            capture.unregister();
            capture = null;
        }
    }
}
