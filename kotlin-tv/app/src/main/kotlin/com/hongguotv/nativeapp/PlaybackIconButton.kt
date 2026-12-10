// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.widget.TextView

/** Icon-only transport control; text remains the accessible action name. */
internal class PlaybackIconButton(
    context: Context,
    private val action: String,
    private var scale: Float = 1f,
) : TextView(context) {
    fun setScale(value: Float) {
        if (scale == value) return
        scale = value
        invalidate()
    }

    init {
        id = generateViewId()
        isFocusable = true
        isFocusableInTouchMode = true
        isClickable = true
        setOnFocusChangeListener { _, _ -> paintFocus() }
        paintFocus()
    }
    private fun paintFocus() {
        background = TvStyle.shape(context, Color.TRANSPARENT,
            if (hasFocus()) Color.WHITE else Color.TRANSPARENT, radius = 12)
        invalidate()
    }
    override fun onTextChanged(text: CharSequence?, start: Int, lengthBefore: Int, lengthAfter: Int) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter)
        contentDescription = text
        invalidate()
    }
    override fun onDraw(canvas: Canvas) {
        if (action == "speed" || action == "quality") {
            val label = text.toString().substringAfterLast(' ')
            val pen = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (if (action == "quality") 11 else 15) * resources.displayMetrics.scaledDensity * scale
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                textAlign = android.graphics.Paint.Align.CENTER
            }
            canvas.drawText(label, width / 2f, height / 2f - (pen.ascent() + pen.descent()) / 2f, pen)
            return
        }
        // 锁定按钮使用红苹果图标（锁定=完整苹果，解锁=带小缺口）。
        if (action == "lock") {
            val s = (22 * resources.displayMetrics.density * scale).toInt().coerceAtLeast(16)
            val cx = width / 2f
            val cy = height / 2f + s * 0.05f
            val r = s * 0.34f
            val body = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(229, 57, 53)
                style = android.graphics.Paint.Style.FILL
            }
            // 苹果主体：左右两个上凸圆 + 下方椭圆，形成顶部微凹的心形轮廓。
            canvas.drawCircle(cx - r * 0.55f, cy - r * 0.1f, r * 0.74f, body)
            canvas.drawCircle(cx + r * 0.55f, cy - r * 0.1f, r * 0.74f, body)
            canvas.drawOval(cx - r, cy - r * 0.5f, cx + r, cy + r * 1.02f, body)
            // 果梗
            val stem = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(121, 85, 72)
                strokeWidth = s * 0.09f
                style = android.graphics.Paint.Style.STROKE
                strokeCap = android.graphics.Paint.Cap.ROUND
            }
            canvas.drawLine(cx, cy - r * 0.6f, cx + s * 0.06f, cy - r * 1.15f, stem)
            // 绿叶
            val leaf = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(76, 175, 80)
                style = android.graphics.Paint.Style.FILL
            }
            canvas.drawOval(cx + s * 0.04f, cy - r * 1.3f, cx + s * 0.46f, cy - r * 0.72f, leaf)
            return
        }
        val kind = when (action) {
            "transport-play" -> if (text.toString() == "暂停") 11 else 10
            "episodes" -> 1
            "danmaku" -> 13
            "comments" -> 14
            "lock" -> 15
            else -> 4
        }
        val size = (18 * resources.displayMetrics.density * scale).toInt().coerceAtLeast(13)
        // The playback HUD uses a dark scrim in every app theme.
        TvGlyph(kind, size, Color.WHITE).apply {
            setBounds((width - size) / 2, (height - size) / 2, (width + size) / 2, (height + size) / 2)
            draw(canvas)
        }
    }
}
