package com.termux.zerocore.dialog

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.blockchain.ub.util.custom.dialog.BaseDialogDown
import com.termux.R
import com.termux.zerocore.clipboard.ClipboardPolicy
import com.termux.zerocore.dialog.adapter.CommonCommandsAdapter
import com.termux.zerocore.settings.ZeroTermuxSettingsActivity
import com.termux.zerocore.utils.FileIOUtils
import com.termux.zerocore.utils.SingletonCommunicationUtils

// 剪贴板历史弹窗，列表只加载当前页
class CommonCommandsDialog : BaseDialogDown {
    private var recycler: RecyclerView? = null
    private var note: TextView? = null
    private var adapter: CommonCommandsAdapter? = null
    // 这些状态用来挡住过期回调
    private var active = false
    private var generation = 0L
    private var loading = false
    private var exhausted = false
    private var mutating = false

    constructor(context: Context) : super(context)
    constructor(context: Context, themeResId: Int) : super(context, themeResId)

    // 父类构造时就会调用，别在这里加载数据
    override fun initViewDialog(mView: View) = Unit

    // 真正显示后再初始化列表
    override fun onStart() {
        super.onStart()
        active = true
        recycler = findViewById(R.id.recycler_view)
        note = findViewById(R.id.clipboard_note)
        val listAdapter = CommonCommandsAdapter(::delete, ::paste)
        adapter = listAdapter
        recycler?.apply {
            layoutManager = LinearLayoutManager(context)
            this.adapter = listAdapter
            clearOnScrollListeners()
            // 快到底部了，再拿下一页
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                    val layout = rv.layoutManager as? LinearLayoutManager ?: return
                    if (layout.findLastVisibleItemPosition() >= listAdapter.itemCount - 5) {
                        loadPage(false)
                    }
                }
            })
        }
        findViewById<TextView>(R.id.clear_text)?.setOnClickListener { clear() }
        findViewById<ImageView>(R.id.settings_img)?.setOnClickListener {
            mContext.startActivity(Intent(mContext, ZeroTermuxSettingsActivity::class.java))
        }
        refresh()
    }

    // 关闭时断开列表，旧回调也作废
    override fun onStop() {
        active = false
        generation++
        loading = false
        mutating = false
        recycler?.clearOnScrollListeners()
        recycler?.adapter = null
        adapter = null
        recycler = null
        note = null
        super.onStop()
    }

    // 刷新就从第一页重新查
    private fun refresh() {
        generation++
        loading = false
        exhausted = false
        mutating = false
        loadPage(true)
    }

    // 正在加载或已经到底，就不重复查
    private fun loadPage(reset: Boolean) {
        if (!active || loading || mutating || (!reset && exhausted)) return
        val current = adapter ?: return
        val before = if (reset) null else current.lastId() ?: return
        // 记住这次请求的版本
        val request = generation
        loading = true
        FileIOUtils.getClipBoardData(before) { result ->
            // 页面关了或版本变了，结果直接丢掉
            if (!active || request != generation) return@getClipBoardData
            loading = false
            result.onSuccess { page ->
                if (reset) current.replace(page) else current.append(page)
                // 不满一页，说明已经翻到底
                exhausted = page.size < ClipboardPolicy.PAGE_SIZE
                val empty = current.itemCount == 0
                note?.visibility = if (empty) View.VISIBLE else View.GONE
                recycler?.visibility = if (empty) View.INVISIBLE else View.VISIBLE
            }.onFailure { showFailure() }
        }
    }

    // 删除期间先别接受第二次修改
    private fun delete(id: Long) {
        if (!active || mutating) return
        generation++
        mutating = true
        val request = generation
        FileIOUtils.deleteClipBoardString(id) { result ->
            if (!active || request != generation) return@deleteClipBoardString
            if (result.isFailure) showFailure()
            refresh()
        }
    }

    // 清空后重新显示第一页
    private fun clear() {
        if (!active || mutating) return
        generation++
        mutating = true
        val request = generation
        FileIOUtils.clearClipBoardString { result ->
            if (!active || request != generation) return@clearClipBoardString
            if (result.isFailure) showFailure()
            else if (result.getOrNull() == false) {
                Toast.makeText(context, R.string.clipboard_history_cleanup_pending, Toast.LENGTH_SHORT).show()
            }
            refresh()
        }
    }

    // 点了才查全文，拿到后发给终端
    private fun paste(id: Long) {
        if (!active || mutating) return
        generation++
        mutating = true
        val request = generation
        FileIOUtils.getClipBoardContent(id) { result ->
            if (!active || request != generation) return@getClipBoardContent
            val data = result.getOrNull()
            // 记录可能已被删掉，失败就刷新
            if (data == null) {
                showFailure()
                refresh()
            } else {
                SingletonCommunicationUtils.getInstance().getmSingletonCommunicationListener()
                    .sendTextToTerminal(data)
                dismiss()
            }
        }
    }

    private fun showFailure() {
        Toast.makeText(context, R.string.clipboard_history_error, Toast.LENGTH_SHORT).show()
    }

    override fun getContentView(): Int = R.layout.dialog_common_command

    // 旧入口先留着，免得别处调用报错
    @Suppress("UNUSED_PARAMETER")
    fun setFindKey(key: Int) = Unit
}
