// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

// 播放结束后的推荐覆盖层（类似 B 站视频结束页）：触摸友好的相关剧卡片 + 操作按钮。

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.hongguotv.core.RelatedWork

internal class EndRecommendationOverlay(
    private val context: Context,
    private val loadCover: (ImageView, String) -> Unit,
    private val onReplay: () -> Unit,
    private val onNextEpisode: () -> Unit,
    private val onOpen: (RelatedWork) -> Unit,
    private val onClose: () -> Unit,
    private val labelFor: (RelatedWork) -> String = { if (it.upcoming) "待上线" else it.season.ifBlank { "已上线" } },
) {
    private var root: FrameLayout? = null
    private var cardsLine: LinearLayout? = null

    private fun dp(n: Int) = (n * context.resources.displayMetrics.density).toInt()

    private fun label(value: String, size: Float = 15f, color: Int = Color.WHITE) =
        TextView(context).apply {
            text = value
            textSize = size
            setTextColor(color)
            includeFontPadding = false
        }

    fun show(parent: FrameLayout, title: String, hasNext: Boolean) {
        dismiss()
        val overlay = FrameLayout(context).apply {
            setBackgroundColor(Color.argb(222, 11, 15, 21))
            isClickable = true
            isFocusable = true
        }
        root = overlay
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(40), dp(24), dp(24))
        }
        column.addView(
            label("本集播放结束", 26f).apply { setTypeface(null, Typeface.BOLD) },
            LinearLayout.LayoutParams(-2, -2),
        )
        column.addView(
            label("《$title》", 16f, Color.LTGRAY).apply { setPadding(0, dp(6), 0, dp(18)) },
            LinearLayout.LayoutParams(-2, -2),
        )
        val buttons = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        buttons.addView(
            actionButton("重新播放") { onReplay() },
            LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(12) },
        )
        if (hasNext) {
            buttons.addView(
                actionButton("播放下一集") { onNextEpisode() },
                LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(12) },
            )
        }
        buttons.addView(
            actionButton("返回") { onClose() },
            LinearLayout.LayoutParams(-2, -2),
        )
        column.addView(buttons)
        column.addView(
            label("相关推荐", 20f).apply {
                setTypeface(null, Typeface.BOLD)
                setPadding(0, dp(28), 0, dp(10))
            },
            LinearLayout.LayoutParams(-2, -2),
        )
        val loading = label("正在加载相关推荐…", 14f, Color.LTGRAY)
        loading.id = View.generateViewId()
        column.addView(loading)
        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
        }
        val line = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        cardsLine = line
        scroll.addView(line)
        column.addView(scroll, LinearLayout.LayoutParams(-1, -2))
        overlay.addView(
            column,
            FrameLayout.LayoutParams(-1, -1).apply { gravity = Gravity.CENTER },
        )
        parent.addView(overlay, FrameLayout.LayoutParams(-1, -1))
    }

    private fun actionButton(text: String, action: () -> Unit) =
        TextView(context).apply {
            this.text = text
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(10), dp(18), dp(10))
            background = TvStyle.card(context, false)
            setOnClickListener { action() }
        }

    fun setRecommendations(rows: List<RelatedWork>) {
        val line = cardsLine ?: return
        line.removeAllViews()
        if (rows.isEmpty()) return
        rows.take(20).forEach { work ->
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(4), dp(4), dp(4), dp(4))
                setOnClickListener { onOpen(work) }
            }
            val poster = ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            card.addView(poster, LinearLayout.LayoutParams(dp(108), dp(150)))
            loadCover(poster, work.series.cover)
            card.addView(
                label(work.series.title, 13f).apply {
                    maxLines = 2
                    minLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                },
                LinearLayout.LayoutParams(dp(108), -2),
            )
            card.addView(
                label(
                    labelFor(work),
                    11f,
                    Color.LTGRAY,
                ),
                LinearLayout.LayoutParams(dp(108), -2),
            )
            line.addView(card, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(10) })
        }
    }

    fun dismiss() {
        val overlay = root ?: return
        root = null
        cardsLine = null
        (overlay.parent as? android.view.ViewGroup)?.removeView(overlay)
    }
}
