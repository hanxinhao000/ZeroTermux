package com.termux.zerocore.clipboard

import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Looper
import android.util.Log

/** 剪贴板监听都放在主线程管理 */
class ClipboardCapture(context: Context) {
    private val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private val repository = ClipboardRepository.get(context)
    private var registered = false
    // 剪贴板有变化就进这里
    private val listener = ClipboardManager.OnPrimaryClipChangedListener {
        if (registered) {
            try {
                // 先看看能不能拿到内容
                val clip = manager.primaryClip
                // 敏感内容不记进历史
                if (clip != null && clip.itemCount > 0 &&
                    !(Build.VERSION.SDK_INT >= 24 &&
                        clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true)) {
                    // 这里只收第一条文字
                    clip.getItemAt(0).text?.let(repository::capture)
                }
            } catch (e: Exception) {
                Log.w("ClipboardCapture", "Clipboard read failed: " + e.javaClass.simpleName)
            }
        }
    }

    // 监听只注册一次
    fun register() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (registered) return
        // 先准备好旧数据迁移
        repository.initialize()
        manager.addPrimaryClipChangedListener(listener)
        registered = true
    }

    // 用完记得把监听解除
    fun unregister() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (!registered) return
        registered = false
        manager.removePrimaryClipChangedListener(listener)
    }
}
