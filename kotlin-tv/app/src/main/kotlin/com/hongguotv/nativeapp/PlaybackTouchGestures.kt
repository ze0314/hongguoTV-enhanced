// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

// 播放页触摸手势：为触屏设备补充手机端惯用的播放交互。
// - 单击：显示/隐藏控制层
// - 双击：暂停 / 播放
// - 左右滑动：调整播放进度（实时预览，松手确认）
// - 上下滑动：上滑=下一集、下滑=上一集（抖音式，松手触发）
// - 长按：进入 2 倍速；长按期间上下滑动在倍速档位间调整（上滑加速、下滑减速），松手锁定当前倍速

import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs

internal interface PlaybackTouchController {
    /** 播放页手势是否允许生效（非弹窗、非错误、播放器就绪）。 */
    fun isGestureEnabled(): Boolean

    fun currentPositionMs(): Long

    fun durationMs(): Long

    /** 左右滑动实时预览目标位置。 */
    fun seekPreviewTo(positionMs: Long)

    /** 左右滑动松手，确认跳到预览位置。 */
    fun commitSeek()

    fun skipEpisode(direction: Int)

    /** 长按开始：进入 2 倍速。 */
    fun speedUpStart()

    /** 长按结束：锁定当前倍速（不再恢复原速）。 */
    fun speedUpEnd()

    /** 长按期间上下滑动调整倍速，direction>0 加速、<0 减速。 */
    fun adjustSpeed(direction: Int)

    fun toggleControls()

    fun togglePlayPause()
}

internal class PlaybackTouchGestures(
    private val view: View,
    private val controller: PlaybackTouchController,
) : View.OnTouchListener {
    private val touchSlop = ViewConfiguration.get(view.context).scaledTouchSlop
    private val detector = GestureDetector(
        view.context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean {
                downY = e.y
                return true
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                controller.toggleControls()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                controller.togglePlayPause()
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                if (!controller.isGestureEnabled()) return
                speedMode = true
                speedAccum = 0f
                speedLastY = e.y
                controller.speedUpStart()
            }

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float,
            ): Boolean {
                if (!controller.isGestureEnabled()) return false
                // 长按后的滚动由 onTouch 直接处理（GestureDetector 长按后不会再回调 onScroll）。
                if (speedMode) return true
                // e1 为按下时的起始事件，Android 接口将其标注为可空；缺失时本次滚动无法计算位移。
                val start = e1 ?: return false
                if (!tracking) {
                    val dx = e2.x - start.x
                    val dy = e2.y - start.y
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        tracking = true
                        horizontal = abs(dx) > abs(dy)
                        if (horizontal) basePosition = controller.currentPositionMs()
                    }
                }
                if (tracking && horizontal) {
                    val totalX = e2.x - start.x
                    val duration = controller.durationMs()
                    if (duration > 0) {
                        val msPerPx = duration / (view.width * 0.7f).coerceAtLeast(1f)
                        val target = (basePosition + totalX * msPerPx).toLong().coerceIn(0L, duration)
                        previewed = true
                        controller.seekPreviewTo(target)
                    }
                }
                return true
            }
        }
    )

    private var tracking = false
    private var horizontal = false
    private var speedMode = false
    private var basePosition = 0L
    private var previewed = false
    private var speedAccum = 0f
    private var speedLastY = 0f
    private var downY = 0f

    override fun onTouch(v: View, event: MotionEvent): Boolean {
        // 长按已激活：绕过 GestureDetector，自行处理滑动调倍速与松手锁定。
        if (speedMode) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    val dy = event.y - speedLastY
                    speedLastY = event.y
                    speedAccum += dy
                    val step = (view.height * 0.06f).coerceAtLeast(touchSlop.toFloat())
                    if (speedAccum <= -step) {
                        controller.adjustSpeed(1)
                        speedAccum = 0f
                    } else if (speedAccum >= step) {
                        controller.adjustSpeed(-1)
                        speedAccum = 0f
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    speedMode = false
                    controller.speedUpEnd()
                    resetGesture()
                    return true
                }
            }
        }
        detector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (tracking) {
                    if (horizontal && previewed) {
                        controller.commitSeek()
                    } else if (!horizontal) {
                        // 上下滑动松手切集：只要滑动一下（超过 touchSlop 一点）即触发。
                        // 抖音式方向：上滑=下一集，下滑=上一集。
                        val totalY = event.y - downY
                        val threshold = (touchSlop * 1.5f)
                        if (totalY <= -threshold) controller.skipEpisode(1)
                        else if (totalY >= threshold) controller.skipEpisode(-1)
                    }
                }
                resetGesture()
            }
        }
        return true
    }

    private fun resetGesture() {
        tracking = false
        horizontal = false
        speedMode = false
        basePosition = 0L
        previewed = false
        speedAccum = 0f
        speedLastY = 0f
        downY = 0f
    }
}
