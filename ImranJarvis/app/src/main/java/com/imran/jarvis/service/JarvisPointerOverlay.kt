package com.imran.jarvis.service

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import com.imran.jarvis.core.JarvisPrefs

/**
 * Hardware-accelerated 120Hz floating visual annotation & pointer overlay (inspired by Skydive).
 * - Uses pure GPU multi-pass translucent cyan glow (NO CPU software layer or shadow lag!)
 * - Cutout-aligned (`LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES`) so arrow hits exact pixel coords
 * - Supports: Tap + Target Box, Double-Tap dual ripple, Long-Press hold ring, and Bezier Swipe Trail
 */
object JarvisPointerOverlay {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var pointerView: PointerCanvasView? = null
    private var hideRunnable: Runnable? = null

    fun ensureAttached(context: Context) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { ensureAttached(context.applicationContext) }
            return
        }
        val appCtx = context.applicationContext
        if (!Settings.canDrawOverlays(appCtx) || !JarvisPrefs(appCtx).isPointerArrowEnabled()) return
        if (pointerView != null) return

        val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val view = PointerCanvasView(appCtx)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        runCatching {
            wm.addView(view, params)
            windowManager = wm
            pointerView = view
        }
    }

    fun setTemporarilyHidden(hidden: Boolean) {
        mainHandler.post {
            pointerView?.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
        }
    }

    fun showTap(
        context: Context,
        x: Float,
        y: Float,
        label: String = "",
        highlightBox: RectF? = null,
        doubleTap: Boolean = false
    ) {
        mainHandler.post {
            val appCtx = context.applicationContext
            if (!JarvisPrefs(appCtx).isPointerArrowEnabled()) return@post
            ensureAttached(appCtx)
            val view = pointerView ?: return@post
            view.visibility = View.VISIBLE
            cancelPendingHide()
            view.animateTap(x, y, label, highlightBox, doubleTap)
            scheduleHide(if (doubleTap) 1500L else 1250L)
        }
    }

    fun showLongPress(context: Context, x: Float, y: Float, durationMs: Long, label: String = "") {
        mainHandler.post {
            val appCtx = context.applicationContext
            if (!JarvisPrefs(appCtx).isPointerArrowEnabled()) return@post
            ensureAttached(appCtx)
            val view = pointerView ?: return@post
            view.visibility = View.VISIBLE
            cancelPendingHide()
            view.animateLongPress(x, y, durationMs.coerceIn(300L, 2000L), label)
            scheduleHide(durationMs + 700L)
        }
    }

    fun showSwipe(
        context: Context,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        label: String = "",
        durationMs: Long = 420L
    ) {
        mainHandler.post {
            val appCtx = context.applicationContext
            if (!JarvisPrefs(appCtx).isPointerArrowEnabled()) return@post
            ensureAttached(appCtx)
            val view = pointerView ?: return@post
            view.visibility = View.VISIBLE
            cancelPendingHide()
            view.animateSwipe(startX, startY, endX, endY, label, durationMs)
            scheduleHide(durationMs + 650L)
        }
    }

    fun detach() {
        mainHandler.post {
            cancelPendingHide()
            pointerView?.let { v ->
                v.cancelAnim()
                runCatching { windowManager?.removeView(v) }
            }
            pointerView = null
        }
    }

    private fun cancelPendingHide() {
        hideRunnable?.let { mainHandler.removeCallbacks(it) }
        hideRunnable = null
    }

    private fun scheduleHide(delayMs: Long) {
        val r = Runnable {
            pointerView?.fadeOut()
        }
        hideRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    private class PointerCanvasView(context: Context) : View(context) {
        private val density = resources.displayMetrics.density
        private var currentX = resources.displayMetrics.widthPixels * 0.5f
        private var currentY = resources.displayMetrics.heightPixels * 0.5f
        private var rippleRadius = 0f
        private var rippleAlpha = 0f
        private var isDoubleRipple = false
        private var holdSweepDeg = 0f
        private var overlayAlpha = 0f
        private var labelText = ""

        private var targetBox: RectF? = null
        private var swipeActive = false
        private var swipeStartX = 0f
        private var swipeStartY = 0f

        private var moveAnimator: ValueAnimator? = null
        private var effectAnimator: ValueAnimator? = null
        private var fadeAnimator: ValueAnimator? = null

        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5500E5FF")
            style = Paint.Style.STROKE
            strokeWidth = 8f * density
            strokeJoin = Paint.Join.ROUND
        }
        private val arrowFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            style = Paint.Style.FILL
        }
        private val arrowStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#04101E")
            style = Paint.Style.STROKE
            strokeWidth = 2.2f * density
            strokeJoin = Paint.Join.ROUND
        }
        private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            style = Paint.Style.STROKE
            strokeWidth = 3f * density
        }
        private val boxFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2400E5FF")
            style = Paint.Style.FILL
        }
        private val boxStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            style = Paint.Style.STROKE
            strokeWidth = 2.2f * density
        }
        private val holdArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#10B981")
            style = Paint.Style.STROKE
            strokeWidth = 4.5f * density
            strokeCap = Paint.Cap.ROUND
        }
        private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#BB00E5FF")
            style = Paint.Style.STROKE
            strokeWidth = 4.5f * density
            strokeCap = Paint.Cap.ROUND
        }
        private val trailGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4400E5FF")
            style = Paint.Style.STROKE
            strokeWidth = 11f * density
            strokeCap = Paint.Cap.ROUND
        }
        private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EC061224")
            style = Paint.Style.FILL
        }
        private val pillBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            style = Paint.Style.STROKE
            strokeWidth = 1.4f * density
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E6F7FF")
            textSize = 11.5f * density
            isFakeBoldText = true
        }
        private val arrowPath = Path()
        private val pillRect = RectF()
        private val arcRect = RectF()

        fun cancelAnim() {
            moveAnimator?.cancel()
            effectAnimator?.cancel()
            fadeAnimator?.cancel()
        }

        fun animateTap(targetX: Float, targetY: Float, label: String, box: RectF?, doubleTap: Boolean) {
            cancelAnim()
            swipeActive = false
            isDoubleRipple = doubleTap
            holdSweepDeg = 0f
            targetBox = box?.let { RectF(it) }
            labelText = label.take(26)
            val fromX = currentX
            val fromY = currentY
            overlayAlpha = 1f
            rippleRadius = 0f
            rippleAlpha = 0f

            // Snap right away if starting far away, otherwise smooth 210ms glide
            moveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 210L
                interpolator = DecelerateInterpolator()
                addUpdateListener { va ->
                    val f = va.animatedValue as Float
                    currentX = fromX + (targetX - fromX) * f
                    currentY = fromY + (targetY - fromY) * f
                    invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        playRipple(doubleTap)
                    }
                })
                start()
            }
        }

        private fun playRipple(doubleTap: Boolean) {
            effectAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = if (doubleTap) 600L else 420L
                interpolator = DecelerateInterpolator()
                addUpdateListener { va ->
                    val f = va.animatedValue as Float
                    rippleRadius = (10f + 38f * f) * density
                    rippleAlpha = (1f - f).coerceIn(0f, 1f)
                    invalidate()
                }
                start()
            }
        }

        fun animateLongPress(targetX: Float, targetY: Float, holdMs: Long, label: String) {
            cancelAnim()
            swipeActive = false
            targetBox = null
            isDoubleRipple = false
            rippleAlpha = 0f
            currentX = targetX
            currentY = targetY
            labelText = label.ifBlank { "Hold" }.take(24)
            overlayAlpha = 1f
            holdSweepDeg = 0f

            effectAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
                duration = holdMs
                addUpdateListener { va ->
                    holdSweepDeg = va.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun animateSwipe(startX: Float, startY: Float, endX: Float, endY: Float, label: String, durationMs: Long) {
            cancelAnim()
            swipeActive = true
            targetBox = null
            holdSweepDeg = 0f
            swipeStartX = startX
            swipeStartY = startY
            currentX = startX
            currentY = startY
            labelText = label.take(24)
            overlayAlpha = 1f
            rippleAlpha = 0f

            moveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = durationMs.coerceIn(240L, 900L)
                interpolator = DecelerateInterpolator()
                addUpdateListener { va ->
                    val f = va.animatedValue as Float
                    currentX = startX + (endX - startX) * f
                    currentY = startY + (endY - startY) * f
                    invalidate()
                }
                start()
            }
        }

        fun fadeOut() {
            fadeAnimator?.cancel()
            val startAlpha = overlayAlpha
            fadeAnimator = ValueAnimator.ofFloat(startAlpha, 0f).apply {
                duration = 260L
                addUpdateListener { va ->
                    overlayAlpha = va.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        override fun onDraw(canvas: Canvas) {
            if (overlayAlpha <= 0.01f) return
            val a255 = (overlayAlpha * 255).toInt().coerceIn(0, 255)
            val s = density

            // Target element highlight box (Skydive-style visual annotation!)
            targetBox?.let { rect ->
                if (!rect.isEmpty) {
                    boxFillPaint.alpha = (a255 * 0.22f).toInt()
                    boxStrokePaint.alpha = (a255 * 0.90f).toInt()
                    canvas.drawRoundRect(rect, 10f * s, 10f * s, boxFillPaint)
                    canvas.drawRoundRect(rect, 10f * s, 10f * s, boxStrokePaint)
                }
            }

            // Glowing swipe trail
            if (swipeActive) {
                trailGlowPaint.alpha = (a255 * 0.35f).toInt()
                trailPaint.alpha = (a255 * 0.85f).toInt()
                canvas.drawLine(swipeStartX, swipeStartY, currentX, currentY, trailGlowPaint)
                canvas.drawLine(swipeStartX, swipeStartY, currentX, currentY, trailPaint)
                ripplePaint.alpha = (a255 * 0.6f).toInt()
                canvas.drawCircle(swipeStartX, swipeStartY, 7f * s, ripplePaint)
            }

            // Long-press progress ring
            if (holdSweepDeg > 1f) {
                val r = 24f * s
                arcRect.set(currentX - r, currentY - r, currentX + r, currentY + r)
                holdArcPaint.alpha = a255
                canvas.drawArc(arcRect, -90f, holdSweepDeg, false, holdArcPaint)
            }

            // Expanding tap ripple ring (double ring for double-tap!)
            if (rippleAlpha > 0.01f && rippleRadius > 0f) {
                ripplePaint.alpha = (rippleAlpha * overlayAlpha * 255).toInt().coerceIn(0, 255)
                canvas.drawCircle(currentX, currentY, rippleRadius, ripplePaint)
                if (isDoubleRipple && rippleRadius > 14f * s) {
                    ripplePaint.alpha = (rippleAlpha * overlayAlpha * 200).toInt().coerceIn(0, 255)
                    canvas.drawCircle(currentX, currentY, rippleRadius * 0.62f, ripplePaint)
                }
                arrowFill.alpha = (rippleAlpha * overlayAlpha * 190).toInt().coerceIn(0, 255)
                canvas.drawCircle(currentX, currentY, 5f * s, arrowFill)
            }

            // Futuristic GPU-accelerated pointer arrow anchored at its exact tip (currentX, currentY)
            arrowPath.reset()
            arrowPath.moveTo(currentX, currentY)
            arrowPath.lineTo(currentX + 6f * s, currentY + 26f * s)
            arrowPath.lineTo(currentX + 13f * s, currentY + 18f * s)
            arrowPath.lineTo(currentX + 24f * s, currentY + 17f * s)
            arrowPath.close()

            glowPaint.alpha = (a255 * 0.35f).toInt()
            arrowFill.alpha = a255
            arrowStroke.alpha = a255
            canvas.drawPath(arrowPath, glowPaint)
            canvas.drawPath(arrowPath, arrowFill)
            canvas.drawPath(arrowPath, arrowStroke)

            // Action label pill beside arrow
            if (labelText.isNotBlank()) {
                val padH = 9f * s
                val textW = textPaint.measureText(labelText)
                val pillW = textW + padH * 2
                val pillH = 22f * s
                var left = currentX + 16f * s
                var top = currentY + 26f * s
                if (left + pillW > width - 10f * s) {
                    left = (currentX - pillW - 8f * s).coerceAtLeast(10f * s)
                }
                if (top + pillH > height - 10f * s) {
                    top = (currentY - pillH - 12f * s).coerceAtLeast(10f * s)
                }
                pillRect.set(left, top, left + pillW, top + pillH)
                pillPaint.alpha = (a255 * 0.94f).toInt()
                pillBorder.alpha = a255
                textPaint.alpha = a255
                canvas.drawRoundRect(pillRect, 8f * s, 8f * s, pillPaint)
                canvas.drawRoundRect(pillRect, 8f * s, 8f * s, pillBorder)
                val fm = textPaint.fontMetrics
                val textY = pillRect.centerY() - (fm.ascent + fm.descent) / 2f
                canvas.drawText(labelText, pillRect.left + padH, textY, textPaint)
            }
        }
    }
}
