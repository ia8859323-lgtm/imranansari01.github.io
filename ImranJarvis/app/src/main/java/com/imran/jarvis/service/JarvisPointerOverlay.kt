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
 * Full-screen transparent non-touchable floating overlay displaying an animated cyan
 * Pointer Arrow + expanding tap ripple ring + swipe trail + compact action label pill.
 * Lets the user visually watch Jarvis operate YouTube or any other app in real time.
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

    fun showTap(context: Context, x: Float, y: Float, label: String = "") {
        mainHandler.post {
            val appCtx = context.applicationContext
            if (!JarvisPrefs(appCtx).isPointerArrowEnabled()) return@post
            ensureAttached(appCtx)
            val view = pointerView ?: return@post
            view.visibility = View.VISIBLE
            cancelPendingHide()
            view.animateTap(x, y, label)
            scheduleHide(1350L)
        }
    }

    fun showSwipe(context: Context, startX: Float, startY: Float, endX: Float, endY: Float, label: String = "") {
        mainHandler.post {
            val appCtx = context.applicationContext
            if (!JarvisPrefs(appCtx).isPointerArrowEnabled()) return@post
            ensureAttached(appCtx)
            val view = pointerView ?: return@post
            view.visibility = View.VISIBLE
            cancelPendingHide()
            view.animateSwipe(startX, startY, endX, endY, label)
            scheduleHide(1050L)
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
        private var overlayAlpha = 0f
        private var labelText = ""

        private var swipeActive = false
        private var swipeStartX = 0f
        private var swipeStartY = 0f

        private var moveAnimator: ValueAnimator? = null
        private var fadeAnimator: ValueAnimator? = null

        private val arrowFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            style = Paint.Style.FILL
            setShadowLayer(12f * density, 0f, 0f, Color.parseColor("#00E5FF"))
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
        private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#AA00E5FF")
            style = Paint.Style.STROKE
            strokeWidth = 4.5f * density
            strokeCap = Paint.Cap.ROUND
        }
        private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E6061224")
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

        init {
            setLayerType(LAYER_TYPE_SOFTWARE, null)
        }

        fun cancelAnim() {
            moveAnimator?.cancel()
            fadeAnimator?.cancel()
        }

        fun animateTap(targetX: Float, targetY: Float, label: String) {
            cancelAnim()
            swipeActive = false
            labelText = label.take(24)
            val fromX = currentX
            val fromY = currentY
            overlayAlpha = 1f
            rippleRadius = 0f
            rippleAlpha = 0f

            moveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 320L
                interpolator = DecelerateInterpolator()
                addUpdateListener { va ->
                    val f = va.animatedValue as Float
                    currentX = fromX + (targetX - fromX) * f
                    currentY = fromY + (targetY - fromY) * f
                    invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        playRipple()
                    }
                })
                start()
            }
        }

        private fun playRipple() {
            moveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 460L
                interpolator = DecelerateInterpolator()
                addUpdateListener { va ->
                    val f = va.animatedValue as Float
                    rippleRadius = (10f + 36f * f) * density
                    rippleAlpha = (1f - f).coerceIn(0f, 1f)
                    invalidate()
                }
                start()
            }
        }

        fun animateSwipe(startX: Float, startY: Float, endX: Float, endY: Float, label: String) {
            cancelAnim()
            swipeActive = true
            swipeStartX = startX
            swipeStartY = startY
            currentX = startX
            currentY = startY
            labelText = label.take(24)
            overlayAlpha = 1f
            rippleAlpha = 0f

            moveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 420L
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
                duration = 280L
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

            // Swipe trail
            if (swipeActive) {
                trailPaint.alpha = (a255 * 0.72f).toInt()
                canvas.drawLine(swipeStartX, swipeStartY, currentX, currentY, trailPaint)
                ripplePaint.alpha = (a255 * 0.55f).toInt()
                canvas.drawCircle(swipeStartX, swipeStartY, 7f * density, ripplePaint)
            }

            // Expanding tap ripple ring
            if (rippleAlpha > 0.01f && rippleRadius > 0f) {
                ripplePaint.alpha = (rippleAlpha * overlayAlpha * 255).toInt().coerceIn(0, 255)
                canvas.drawCircle(currentX, currentY, rippleRadius, ripplePaint)
                // Inner bright dot
                arrowFill.alpha = (rippleAlpha * overlayAlpha * 180).toInt().coerceIn(0, 255)
                canvas.drawCircle(currentX, currentY, 5f * density, arrowFill)
            }

            // Sleek futuristic pointer arrow anchored at its tip (currentX, currentY)
            val s = density
            arrowPath.reset()
            arrowPath.moveTo(currentX, currentY)
            arrowPath.lineTo(currentX + 6f * s, currentY + 26f * s)
            arrowPath.lineTo(currentX + 13f * s, currentY + 18f * s)
            arrowPath.lineTo(currentX + 24f * s, currentY + 17f * s)
            arrowPath.close()

            arrowFill.alpha = a255
            arrowStroke.alpha = a255
            canvas.drawPath(arrowPath, arrowFill)
            canvas.drawPath(arrowPath, arrowStroke)

            // Optional floating label pill beside arrow tail
            if (labelText.isNotBlank()) {
                val padH = 9f * s
                val textW = textPaint.measureText(labelText)
                val pillW = textW + padH * 2
                val pillH = 22f * s
                var left = currentX + 16f * s
                val top = currentY + 26f * s
                if (left + pillW > width - 8f * s) {
                    left = (currentX - pillW - 8f * s).coerceAtLeast(8f * s)
                }
                pillRect.set(left, top, left + pillW, top + pillH)
                pillPaint.alpha = (a255 * 0.92f).toInt()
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
