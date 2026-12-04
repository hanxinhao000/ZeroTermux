package com.termux.zerocore.dialog.adapter

import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.xh_lib.utils.UUtils
import com.termux.R
import com.termux.zerocore.clipboard.ClipboardPreview
import com.termux.zerocore.dialog.view_holder.CommonCommandsHolder

// 列表只保存短预览，不留整段正文
class CommonCommandsAdapter(
    private val onDelete: (Long) -> Unit,
    private val onClick: (Long) -> Unit
) : RecyclerView.Adapter<CommonCommandsHolder>() {
    private val items = ArrayList<ClipboardPreview>()

    init {
        // 每条用数据库 ID，刷新时更稳
        setHasStableIds(true)
    }

    override fun getItemId(position: Int): Long = items[position].id
    override fun getItemCount(): Int = items.size
    fun lastId(): Long? = items.lastOrNull()?.id

    // 刷新时换掉当前页
    fun replace(page: List<ClipboardPreview>) {
        items.clear()
        items.addAll(page)
        notifyDataSetChanged()
    }

    // 往下翻时只追加新一页
    fun append(page: List<ClipboardPreview>) {
        val start = items.size
        if (page.isEmpty()) return
        items.addAll(page)
        // 上一页最后那条分隔线要重新画
        if (start > 0) notifyItemChanged(start - 1)
        notifyItemRangeInserted(start, page.size)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CommonCommandsHolder =
        CommonCommandsHolder(UUtils.getViewLayViewGroup(R.layout.item_commend, parent))

    // 只绑定预览，正文点击后再查
    override fun onBindViewHolder(holder: CommonCommandsHolder, position: Int) {
        val item = items[position]
        holder.clip_name?.text = UUtils.getString(R.string.clipboard_title) + item.preview
        holder.clip_msg?.text = UUtils.getString(R.string.clipboard_msg) + item.preview
        holder.clip_commend?.text = item.preview
        holder.line_tv?.visibility = if (position == items.lastIndex) View.GONE else View.VISIBLE
        holder.delete?.setOnClickListener { onDelete(item.id) }
        holder.itemView.setOnClickListener { onClick(item.id) }
    }
}
