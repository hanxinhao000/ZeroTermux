package com.termux.zerocore.clipboard

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

/** 开机先把大剪贴板字段挪走，别让 SharedPreferences 整份加载 */
object LegacyClipboardStartup {
    private const val TAG = "ClipboardStartup"
    private const val PREF_NAME = "xinhao.xml"
    private const val STAGED_NAME = "clipboard_history_legacy.xml"

    fun pendingFile(context: Context): File =
        File(context.applicationInfo.dataDir, STAGED_NAME)

    // 一定要在应用和 Provider 读取配置前调用
    @JvmStatic
    fun prepare(context: Context) {
        try {
            prepareDirectory(File(context.applicationInfo.dataDir))
        } catch (e: Exception) {
            // 不输出路径和剪贴板正文
            Log.e(TAG, "Legacy clipboard preparation failed: " + e.javaClass.simpleName)
        }
    }

    // 独立出来，方便在 JVM 测试中模拟中途退出
    internal fun prepareDirectory(dataDir: File) {
        val folder = File(dataDir, "shared_prefs")
        if (!folder.exists()) return
        val prefs = File(folder, PREF_NAME)
        val backup = File(folder, "$PREF_NAME.bak")
        val staged = File(dataDir, STAGED_NAME)

        // AOSP 会优先恢复 .bak，这里先按同样的顺序处理
        if (backup.exists() && !backup.renameTo(prefs)) {
            throw IOException("Cannot restore legacy preferences backup")
        }
        if (prefs.length() <= LegacyClipboardXml.LARGE_XML_THRESHOLD) return

        var stageTemp: File? = null
        val prefsTemp = File.createTempFile("xinhao-small-", ".tmp", folder)
        try {
            // 快照先落盘，后台才有材料可以继续迁移
            if (!staged.exists()) {
                stageTemp = File.createTempFile("clipboard-legacy-", ".tmp", dataDir)
                FileInputStream(prefs).use { input ->
                    FileOutputStream(stageTemp).use { output ->
                        input.copyTo(output, 64 * 1024)
                        output.fd.sync()
                    }
                }
            }
            // 其它配置照留，只剔除剪贴板字段
            val removed = LegacyClipboardXml.writeWithoutKey(prefs, prefsTemp)
            if (!removed) return
            if (stageTemp != null && !stageTemp.renameTo(staged)) {
                throw IOException("Cannot stage legacy clipboard history")
            }
            // 同目录替换是原子操作，旧缓存此时还没建立
            if (!prefsTemp.renameTo(prefs)) {
                throw IOException("Cannot publish reduced preferences")
            }
        } finally {
            stageTemp?.delete()
            prefsTemp.delete()
        }
    }
}
