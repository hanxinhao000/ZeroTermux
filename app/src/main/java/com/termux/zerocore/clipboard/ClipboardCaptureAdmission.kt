package com.termux.zerocore.clipboard

import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicLong

/** 复制事件只占固定名额，队列满时丢新事件并计数 */
internal class ClipboardCaptureAdmission(capacity: Int) {
    private val slots = Semaphore(capacity)
    private val dropped = AtomicLong()

    fun tryAcquire(): Boolean = slots.tryAcquire()
    fun release() = slots.release()

    // 只在 1、2、4、8…… 次丢弃时打印，别刷屏
    fun recordDrop(): Long = dropped.incrementAndGet()
    fun droppedCount(): Long = dropped.get()

    companion object {
        fun shouldLog(count: Long): Boolean = count > 0 && (count and (count - 1)) == 0L
    }
}
