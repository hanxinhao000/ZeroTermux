package com.termux.zerocore.clipboard

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** 整个进程共用一个仓库，读写排队处理 */
class ClipboardRepository private constructor(private val context: Context) {
    // 只开一个工作线程，按顺序做
    private val worker = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS,
        ArrayBlockingQueue<Runnable>(ClipboardPolicy.QUEUE_CAPACITY)
    ) { task -> Thread(task, "clipboard-history") }
    // 复制再频繁，也给界面操作留位置
    private val admission = ClipboardCaptureAdmission(ClipboardPolicy.QUEUE_CAPACITY - 8)
    private val main = Handler(Looper.getMainLooper())
    // 真用到时再打开数据库
    private val database by lazy { ClipboardDatabase.open(context) }
    private var migrated = false
    private var lastContent: String? = null
    private var lastCapture = 0L

    // 旧历史只迁一次，清理失败再补
    private fun prepare() {
        if (!migrated) {
            migrated = LegacyClipboardMigration.migrate(context, database)
            if (!migrated) Log.w(TAG, "Legacy clipboard cleanup will be retried")
        }
    }

    fun initialize() = submit<Unit>({ prepare() })

    // 收到新内容，先做简单检查
    fun capture(content: CharSequence) {
        if (content.isEmpty() || content.length > ClipboardPolicy.MAX_ITEM_BYTES) return
        // 队列满了就跳过，别卡主线程
        if (!admission.tryAcquire()) {
            reportCaptureDrop()
            return
        }
        // 先留一份内容快照
        val value = try {
            content.toString()
        } catch (e: Exception) {
            admission.release()
            throw e
        }
        val capturedAt = SystemClock.elapsedRealtime()
        val timestamp = System.currentTimeMillis()
        // 真正的写库留到后台
        try {
            worker.execute {
                try {
                    persist(value, capturedAt, timestamp)
                } catch (e: Exception) {
                    Log.w(TAG, "Clipboard capture failed: " + e.javaClass.simpleName)
                } finally {
                    // 处理完把名额还回去
                    admission.release()
                }
            }
        } catch (e: RejectedExecutionException) {
            admission.release()
            reportCaptureDrop()
        }
    }

    // 丢弃计数不包含任何剪贴板正文
    private fun reportCaptureDrop() {
        val count = admission.recordDrop()
        if (ClipboardCaptureAdmission.shouldLog(count)) {
            Log.w(TAG, "Clipboard history capture dropped: $count total")
        }
    }

    // 入库前再按实际字节数检查
    private fun persist(value: String, capturedAt: Long, timestamp: Long) {
        val size = ClipboardPolicy.byteSize(value) ?: return
        prepare()
        // 短时间复制一样的，就别存两遍
        if (value == lastContent && capturedAt - lastCapture in 0L until ClipboardPolicy.DEDUP_WINDOW_MS) {
            return
        }
        // 插入和淘汰一起提交，别只做一半
        database.runInTransaction {
            val dao = database.clipboardDao()
            dao.insert(ClipboardEntity(content = value, preview = ClipboardPolicy.preview(value),
                byteSize = size, createdAt = timestamp))
            var count = dao.count()
            var bytes = dao.totalBytes()
            // 超额了就从最旧的开始删
            while (count > ClipboardPolicy.MAX_COUNT || bytes > ClipboardPolicy.MAX_TOTAL_BYTES) {
                val oldest = checkNotNull(dao.oldest())
                check(dao.delete(oldest.id) == 1)
                count--
                bytes -= oldest.byteSize
            }
        }
        lastContent = value
        lastCapture = capturedAt
    }

    // 列表只查预览，往下翻再取下一页
    fun page(before: Long?, callback: (Result<List<ClipboardPreview>>) -> Unit) =
        submit({
            prepare()
            val dao = database.clipboardDao()
            val page = if (before == null) dao.firstPage(ClipboardPolicy.PAGE_SIZE)
            else dao.nextPage(before, ClipboardPolicy.PAGE_SIZE)
            page
        }, callback)

    // 真正点开时才读全文
    fun content(id: Long, callback: (Result<String?>) -> Unit) =
        submit({ prepare(); database.clipboardDao().content(id) }, callback)

    // 按 ID 删除，别误删同内容的记录
    fun delete(id: Long, callback: (Result<Int>) -> Unit) =
        submit({
            prepare()
            val deleted = database.clipboardDao().delete(id)
            lastContent = null
            deleted
        }, callback)

    // 清空时把旧版残留也处理掉
    // 返回 false 表示记录已清空，但旧文件清理还要重试
    fun clear(callback: (Result<Boolean>) -> Unit) =
        submit({
            val cleanupComplete = LegacyClipboardMigration.discard(context, database)
            migrated = cleanupComplete
            lastContent = null
            cleanupComplete
        }, callback)

    // 工作放后台，结果送回主线程
    private fun <T> submit(action: () -> T, callback: ((Result<T>) -> Unit)? = null) {
        try {
            worker.execute {
                val result = try {
                    Result.success(action())
                } catch (e: Exception) {
                    // 异常可能带原文，日志只记类型
                    Log.w(TAG, "Clipboard operation failed: " + e.javaClass.simpleName)
                    Result.failure(e)
                }
                if (callback != null) main.post { callback(result) }
            }
        } catch (e: RejectedExecutionException) {
            Log.w(TAG, "Clipboard queue full")
            if (callback != null) main.post { callback(Result.failure(e)) }
        }
    }

    companion object {
        private const val TAG = "ClipboardRepository"
        @Volatile private var instance: ClipboardRepository? = null

        // 只用一个实例，免得多队列互相抢
        @JvmStatic
        fun get(context: Context): ClipboardRepository =
            instance ?: synchronized(this) {
                instance ?: ClipboardRepository(context.applicationContext).also { instance = it }
            }
    }
}
