// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

// 播放页触摸手势（触屏设备）：
// 屏幕横向分三区——左 1/4：上下滑调亮度；右 1/4：上下滑调音量；
// 中间 1/2：左右滑调进度、上下滑切集、双击暂停/播放、长按倍速并滑动调速。
// 单击（任意区）：显示/隐藏控制层。

import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs

internal interface PlaybackTouchController {
    /** 播放页手势是否允许生效（非弹窗、非错误、播放器就绪、未锁定）。 */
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

    /** 左/右分区开始调节：记录当前亮度/音量起始值。brightness=true 为亮度。 */
    fun zoneAdjustStart(brightness: Boolean)

    /** 分区调节：dy<0 上滑增大，dy>0 下滑减小；height 为视图高度。 */
    fun zoneAdjustMove(dy: Float, height: Int, brightness: Boolean)

    /** 分区调节结束：隐藏提示。 */
    fun zoneAdjustEnd()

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

    // 分区状态：0=中间（切集/快进/倍速），1=左（亮度），2=右（音量）
    private var zone = ZONE_CENTER
    private var zoneActive = false

    override fun onTouch(v: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downY = event.y
                val w = view.width.coerceAtLeast(1)
                zone = when {
                    event.x < w * 0.2f -> ZONE_BRIGHTNESS
                    event.x > w * 0.8f -> ZONE_VOLUME
                    else -> ZONE_CENTER
                }
                if (zone == ZONE_CENTER) {
                    detector.onTouchEvent(event)
                } else {
                    zoneActive = controller.isGestureEnabled()
                    if (zoneActive) controller.zoneAdjustStart(zone == ZONE_BRIGHTNESS)
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (zone == ZONE_CENTER) {
                    // 长按倍速激活：绕过 GestureDetector 自行处理滑动调速。
                    if (speedMode) {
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
                    detector.onTouchEvent(event)
                } else if (zoneActive) {
                    controller.zoneAdjustMove(event.y - downY, view.height, zone == ZONE_BRIGHTNESS)
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (zone == ZONE_CENTER) {
                    if (speedMode) {
                        speedMode = false
                        controller.speedUpEnd()
                        resetGesture()
                        return true
                    }
                    detector.onTouchEvent(event)
                    if (tracking) {
                        if (horizontal && previewed) {
                            controller.commitSeek()
                        } else if (!horizontal) {
                            // 上下滑动松手切集：上滑=下一集，下滑=上一集（轻滑触发）。
                            val totalY = event.y - downY
                            val threshold = touchSlop * 1.5f
                            if (totalY <= -threshold) controller.skipEpisode(1)
                            else if (totalY >= threshold) controller.skipEpisode(-1)
                        }
                    }
                    resetGesture()
                } else {
                    val moved = abs(event.y - downY) > touchSlop
                    if (zoneActive) controller.zoneAdjustEnd()
                    // 两侧区单击（无明显位移）仍然显隐控制层，与其他区域保持一致。
                    if (!moved && event.actionMasked == MotionEvent.ACTION_UP) controller.toggleControls()
                    resetGesture()
                }
                return true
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
        zone = ZONE_CENTER
        zoneActive = false
    }

    private companion object {
        const val ZONE_CENTER = 0
        const val ZONE_BRIGHTNESS = 1
        const val ZONE_VOLUME = 2
    }
}
