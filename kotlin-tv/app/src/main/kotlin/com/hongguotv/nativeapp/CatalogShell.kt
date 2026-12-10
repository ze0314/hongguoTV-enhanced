// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.content.Context
import android.graphics.Color
import android.view.KeyEvent
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.ImageView
import android.widget.Space
import android.widget.TextView

internal interface HandlesHorizontalKeys

/** Fixed navigation rail. Content geometry never changes when the rail gains focus. */
internal class CatalogShell(
    context: Context,
    private val portrait: Boolean,
    private val phone: (View) -> Unit = {},
    private val toggleOrientation: () -> Unit = {},
    private val navigate: (Int) -> Unit,
) : LinearLayout(context) {
    val body = LinearLayout(context).apply { orientation = VERTICAL }
    private val rail = LinearLayout(context)          // 横屏：左侧竖排
    private val topRail = LinearLayout(context)       // 竖屏：顶部工具导航
    private val bottomRail = LinearLayout(context)    // 竖屏：底部主导航
    private val destinations = listOf(0 to "首页", 8 to "随心看", 1 to "找剧", 7 to "搜索", 2 to "排行榜", 3 to "我的", 9 to "扫码", 6 to "设置")
    private val buttons = mutableListOf<TextView>()
    private val buttonsByDest = mutableMapOf<Int, TextView>()
    private var portraitNavOrder = emptyList<TextView>()
    private var orientationButton: TextView? = null
    private var remembered: View? = null
    private var selectedDestination = 0
    val navigation: List<TextView>
        get() = (0..8).map { index -> buttons[destinations.indexOfFirst { it.first == if (index in 3..5) 3 else index }] }

    val hasNavigationFocus: Boolean
        get() = rail.hasFocus() || topRail.hasFocus() || bottomRail.hasFocus() ||
            buttons.any { it.hasFocus() } || orientationButton?.hasFocus() == true

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun buildButtons(horizontal: Boolean, compact: Boolean, portraitSplit: Boolean = false) {
        destinations.forEach { (index, label) ->
            val button = TextView(context).apply {
                id = View.generateViewId()
                text = label
                if (index == 9) contentDescription = "手机扫码控制"
                textSize = if (horizontal || !compact) 14f else 13f
                maxLines = 1
                isFocusable = true
                isClickable = true
                gravity =
                    if (horizontal) android.view.Gravity.CENTER
                    else android.view.Gravity.CENTER_VERTICAL
                val padV = if (horizontal) 8 else if (compact) 6 else 10
                setPadding(dp(if (horizontal) 14 else 10), dp(padV), dp(if (horizontal) 14 else 8), dp(padV))
                compoundDrawablePadding = dp(9)
                setCompoundDrawablesWithIntrinsicBounds(TvGlyph(index, dp(18), TvStyle.muted), null, null, null)
                isSelected = index == selectedDestination
                fun paint() {
                    paintNavigation(this)
                }
                setOnFocusChangeListener { _, _ -> paint() }
                setOnClickListener { if (index == 9) phone(this) else if (index != selectedDestination) navigate(index) else restoreContent() }
                paint()
            }
            buttons += button
            buttonsByDest[index] = button
            if (portraitSplit) return@forEach // 竖屏：由 init 按上下分组顺序加入对应 rail
            if (!horizontal && index == 9) rail.addView(Space(context), LayoutParams(1, 0, 1f))
            if (horizontal) {
                rail.addView(button, LayoutParams(-2, dp(40)).apply { rightMargin = dp(6) })
            } else {
                rail.addView(button, LayoutParams(-1, dp(if (compact) 28 else 38)).apply { bottomMargin = dp(if (compact) 2 else 6) })
            }
        }
    }

    private fun addOrientationButton(horizontal: Boolean, atTop: Boolean = false) {
        val button = TextView(context).apply {
            id = View.generateViewId()
            text = if (portrait) "转横屏" else "转竖屏"
            contentDescription = "切换横竖屏"
            textSize = if (horizontal) 14f else 13f
            maxLines = 1
            isFocusable = true
            isClickable = true
            gravity =
                if (horizontal) android.view.Gravity.CENTER
                else android.view.Gravity.CENTER_VERTICAL
            val padV = if (horizontal) 8 else 10
            setPadding(dp(if (horizontal) 14 else 10), dp(padV), dp(if (horizontal) 14 else 8), dp(padV))
            compoundDrawablePadding = dp(9)
            setCompoundDrawablesWithIntrinsicBounds(TvGlyph(12, dp(18), TvStyle.muted), null, null, null)
            setOnFocusChangeListener { _, _ -> paintOrientation(this) }
            setOnClickListener { toggleOrientation() }
            paintOrientation(this)
        }
        orientationButton = button
        if (horizontal) {
            topRail.addView(button, LayoutParams(-2, dp(40)).apply { rightMargin = dp(6) })
        } else if (atTop) {
            // 横屏时把切换按钮紧跟在 logo 下方，避免手机横屏高度不足时被挤出屏幕
            rail.addView(button, 1, LayoutParams(-1, dp(38)).apply { bottomMargin = dp(6) })
        } else {
            rail.addView(button, LayoutParams(-1, dp(38)).apply { bottomMargin = dp(6) })
        }
    }

    private fun paintOrientation(button: TextView) {
        val focused = button.hasFocus()
        val ink = if (focused) TvStyle.background else TvStyle.muted
        button.background = TvStyle.shape(context, if (focused) TvStyle.text else Color.TRANSPARENT, radius = 12)
        button.setTextColor(ink)
        (button.compoundDrawables[0] as? TvGlyph)?.let { it.ink = ink; it.invalidateSelf() }
    }

    init {
        val compact = resources.configuration.screenHeightDp < 480
        setBackgroundColor(TvStyle.background)
        if (portrait) {
            // 手机竖屏：顶部工具导航（搜索/找剧/扫码/设置/转横屏），底部主导航（首页/随心看/排行榜/我的）
            orientation = VERTICAL
            listOf(topRail, bottomRail).forEach {
                it.orientation = HORIZONTAL
                it.setPadding(dp(8), dp(6), dp(8), dp(6))
                it.setBackgroundColor(TvStyle.background)
            }
            buildButtons(horizontal = true, compact = false, portraitSplit = true)
            val topOrder = listOf(7, 1, 9, 6)     // 搜索、找剧、扫码、设置
            val bottomOrder = listOf(0, 8, 2, 3)  // 首页、随心看、排行榜、我的
            topOrder.forEach { topRail.addView(buttonsByDest[it]!!, LayoutParams(-2, dp(40)).apply { rightMargin = dp(6) }) }
            bottomOrder.forEach { bottomRail.addView(buttonsByDest[it]!!, LayoutParams(0, dp(48), 1f)) }
            addOrientationButton(horizontal = true) // 转横屏追加到顶部导航末尾
            portraitNavOrder = topOrder.map { buttonsByDest[it]!! } +
                listOf(orientationButton!!) +
                bottomOrder.map { buttonsByDest[it]!! }
            // 顶部工具栏可能超出窄屏，包一层横向滚动
            val topScroll = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                clipToPadding = false
            }
            topScroll.addView(topRail)
            addView(topScroll, LayoutParams(-1, dp(52)))
            body.setPadding(dp(12), dp(10), dp(12), dp(12))
            addView(body, LayoutParams(-1, 0, 1f))
            // 底部分隔线，区分内容区与主导航
            addView(View(context).apply { setBackgroundColor(TvStyle.raised) }, LayoutParams(-1, dp(1)))
            // 底部主导航 4 项均分整宽，无需滚动
            addView(bottomRail, LayoutParams(-1, dp(56)))
        } else {
            orientation = HORIZONTAL
            rail.orientation = VERTICAL
            rail.setPadding(dp(12), dp(if (compact) 12 else 20), dp(12), dp(if (compact) 12 else 16))
            rail.setBackgroundColor(TvStyle.background)
            rail.addView(ImageView(context).apply {
                setImageResource(R.drawable.brand_mark)
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "hongguoTV"
                isFocusable = false
                (drawable as? android.graphics.drawable.BitmapDrawable)?.isFilterBitmap = false
            }, LayoutParams(-1, dp(if (compact) 40 else 56)).apply { bottomMargin = dp(if (compact) 12 else 24) })
            buildButtons(horizontal = false, compact = compact)
            addOrientationButton(horizontal = false, atTop = true)
            // 竖排导航可能高于手机横屏可视区域，包一层垂直滚动保证每项都能点/聚焦到
            val railScroll =
                ScrollView(context).apply {
                    isVerticalScrollBarEnabled = false
                    clipToPadding = false
                }
            railScroll.addView(rail)
            addView(railScroll, LayoutParams(dp(112), -1))
            body.setPadding(dp(24), dp(18), dp(24), dp(16))
            addView(body, LayoutParams(0, -1, 1f))
        }
    }

    private fun paintNavigation(button: TextView) {
        val focused = button.hasFocus()
        val ink = if (focused) TvStyle.background else if (button.isSelected) TvStyle.accent else TvStyle.muted
        button.background = TvStyle.shape(context,
            if (focused) TvStyle.text else if (button.isSelected) TvStyle.raised else Color.TRANSPARENT,
            radius = 12)
        button.setTextColor(ink)
        button.typeface = if (button.isSelected || focused) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
        (button.compoundDrawables[0] as? TvGlyph)?.let { it.ink = ink; it.invalidateSelf() }
    }

    fun select(index: Int) {
        selectedDestination = if (index in 3..5) 3 else index
        buttons.forEachIndexed { i, button ->
            button.isSelected = destinations[i].first == selectedDestination
            paintNavigation(button)
        }
    }

    // 竖屏：内容区向上回顶部工具导航，向下回底部主导航；默认落在当前页签，否则用兜底项
    private fun portraitTopTarget(): TextView =
        buttonsByDest[selectedDestination]?.takeIf { it.parent === topRail } ?: buttonsByDest[7]!!

    private fun portraitBottomTarget(): TextView =
        buttonsByDest[selectedDestination]?.takeIf { it.parent === bottomRail } ?: buttonsByDest[0]!!

    fun clearBody() {
        remembered = null
        body.removeAllViews()
    }

    private fun inContent(view: View?): Boolean {
        var current = view
        while (current != null) {
            if (current === body) return true
            current = current.parent as? View
        }
        return false
    }

    override fun requestChildFocus(child: View, focused: View) {
        if (inContent(focused)) remembered = focused
        super.requestChildFocus(child, focused)
    }

    fun restoreContent(): Boolean {
        val target = remembered?.takeIf { inContent(it) && it.isShown && it.isFocusable }
            ?: body.getFocusables(FOCUS_FORWARD).firstOrNull()
        return target?.requestFocus() == true
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val focused = findFocus()
        val order = if (portrait) portraitNavOrder else buttons
        val index = order.indexOf(focused)
        if (index >= 0 && event.keyCode in listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (portrait) when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> order[(index - 1).coerceAtLeast(0)].requestFocus()
                    KeyEvent.KEYCODE_DPAD_RIGHT -> order[(index + 1).coerceAtMost(order.lastIndex)].requestFocus()
                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP -> restoreContent()
                } else when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> buttons[(index - 1).coerceAtLeast(0)].requestFocus()
                    KeyEvent.KEYCODE_DPAD_DOWN -> buttons[(index + 1).coerceAtMost(buttons.lastIndex)].requestFocus()
                    KeyEvent.KEYCODE_DPAD_RIGHT -> restoreContent()
                }
            }
            return true
        }
        // Resolve vertical movement inside the content first, independent of the rail's
        // geometry and stale nextFocus IDs. At the top, provide a direct route home.
        val vertical = event.keyCode == KeyEvent.KEYCODE_DPAD_UP || event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN
        if (event.action == KeyEvent.ACTION_DOWN && vertical && inContent(focused) &&
            focused !is android.widget.AbsListView) {
            val direction = if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP) FOCUS_UP else FOCUS_DOWN
            val next = focused?.focusSearch(direction)
            if (next == null || next === focused || !inContent(next)) {
                val contentTarget = android.view.FocusFinder.getInstance()
                    .findNextFocus(body, focused, direction)
                    ?.takeIf { it !== focused && inContent(it) }
                if (contentTarget != null) contentTarget.requestFocus()
                else if (direction == FOCUS_UP) {
                    if (portrait) portraitTopTarget().requestFocus()
                    else navigation[selectedDestination].requestFocus()
                } else if (direction == FOCUS_DOWN && portrait) {
                    portraitBottomTarget().requestFocus()
                }
                return true
            }
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT &&
            inContent(focused) && focused !is android.widget.AbsListView && focused !is HandlesHorizontalKeys) {
            val next = focused?.focusSearch(FOCUS_LEFT)
            if (next == null || !inContent(next) || next === focused) {
                navigation[selectedDestination].requestFocus()
                return true
            }
        }
        val handled = super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN && vertical && inContent(focused) && !inContent(findFocus())) {
            focused?.requestFocus()
            return true
        }
        return handled
    }
}
