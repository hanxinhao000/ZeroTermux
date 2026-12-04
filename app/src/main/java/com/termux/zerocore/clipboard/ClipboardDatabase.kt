package com.termux.zerocore.clipboard

import android.content.Context
import androidx.room.Room
import java.util.concurrent.Callable

/** Kotlin 这层只转接数据库，Room 注解交给 Java */
class ClipboardDatabase private constructor(private val room: ClipboardRoomDatabase) {
    // DAO 只包装一次就够
    private val dao = ClipboardDao(room.clipboardDao())
    fun clipboardDao(): ClipboardDao = dao

    // 多步改动一起提交
    fun <T> runInTransaction(action: () -> T): T =
        room.runInTransaction(Callable { action() })

    companion object {
        // 用应用 Context，别拿住界面
        fun open(context: Context): ClipboardDatabase =
            ClipboardDatabase(
                Room.databaseBuilder(context.applicationContext,
                    ClipboardRoomDatabase::class.java, "clipboard_history.db").build()
            )
    }
}
