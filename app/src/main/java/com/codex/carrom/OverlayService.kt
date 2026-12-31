package com.codex.carrom

import android.app.Service
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.sqrt

class OverlayService : Service() {
    private var windowManager: WindowManager? = null
    private var rootContainer: FrameLayout? = null
    private var guideView: CarromGuideView? = null
    private var toggleButton: Button? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var isLocked = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        overlayParams = params

        guideView = CarromGuideView(this)

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        toggleButton = Button(this).apply {
            text = "UNLOCKED"
            textSize = 11f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.argb(210, 20, 20, 20))
                cornerRadius = 40f
                setStroke(2, Color.argb(200, 0, 255, 160))
            }
            setPadding(24, 10, 24, 10)
            setOnClickListener { toggleLockMode() }
        }

        val exitButton = Button(this).apply {
            text = "EXIT"
            textSize = 11f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.argb(210, 180, 30, 30))
                cornerRadius = 40f
            }
            setPadding(24, 10, 24, 10)
            setOnClickListener { stopSelf() }
        }

        buttonRow.addView(toggleButton)
        buttonRow.addView(
            exitButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { leftMargin = 12 }
        )

        val rowParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            topMargin = 110
            rightMargin = 24
        }

        rootContainer = FrameLayout(this).apply {
            addView(guideView)
            addView(buttonRow, rowParams)
        }

        windowManager?.addView(rootContainer, params)
    }

    private fun toggleLockMode() {
        val params = overlayParams ?: return
        val container = rootContainer ?: return

        isLocked = !isLocked
        if (isLocked) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            toggleButton?.text = "LOCKED"
            guideView?.setLocked(true)
        } else {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            toggleButton?.text = "UNLOCKED"
            guideView?.setLocked(false)
        }
        windowManager?.updateViewLayout(container, params)
    }

    override fun onDestroy() {
        super.onDestroy()
        rootContainer?.let { windowManager?.removeView(it) }
        rootContainer = null
        guideView = null
        toggleButton = null
    }

    private class CarromGuideView(context: Service) : View(context) {
        private var strikerX = 540f
        private var strikerY = 1650f
        private var coinX = 540f
        private var coinY = 1100f
        private var pocketX = 880f
        private var pocketY = 470f
        private var activeHandle = 1
        private var locked = false

        private val coinRadius = 34f
        private val maxCutAngleDeg = 65f

        private val hitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(240, 0, 255, 160)
            strokeWidth = 7f
            style = Paint.Style.STROKE
        }

        private val missPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(240, 255, 70, 70)
            strokeWidth = 7f
            style = Paint.Style.STROKE
        }

        private val aimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 220, 0)
            strokeWidth = 6f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(22f, 14f), 0f)
        }

        private val ghostPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 90, 90)
            strokeWidth = 5f
            style = Paint.Style.STROKE
        }

        private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(225, 255, 255, 255)
            style = Paint.Style.FILL
        }

        private val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 36f
            isFakeBoldText = true
        }

        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 26f
        }

        fun setLocked(value: Boolean) {
            locked = value
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)

            val cpX = pocketX - coinX
            val cpY = pocketY - coinY
            val cpLen = sqrt(cpX * cpX + cpY * cpY).coerceAtLeast(1f)
            val cpUx = cpX / cpLen
            val cpUy = cpY / cpLen

            val ghostX = coinX - cpUx * (coinRadius * 2f)
            val ghostY = coinY - cpUy * (coinRadius * 2f)

            val sgX = ghostX - strikerX
            val sgY = ghostY - strikerY
            val sgLen = sqrt(sgX * sgX + sgY * sgY).coerceAtLeast(1f)
            val sgUx = sgX / sgLen
            val sgUy = sgY / sgLen

            val dot = (cpUx * sgUx + cpUy * sgUy).coerceIn(-1f, 1f)
            val angleDeg = Math.toDegrees(acos(dot.toDouble())).toFloat()
            val isHit = angleDeg <= maxCutAngleDeg

            canvas.drawLine(coinX, coinY, pocketX, pocketY, if (isHit) hitPaint else missPaint)
            canvas.drawLine(strikerX, strikerY, ghostX, ghostY, aimPaint)
            canvas.drawCircle(ghostX, ghostY, coinRadius, ghostPaint)

            statusPaint.color = if (isHit) Color.rgb(0, 255, 160) else Color.rgb(255, 80, 80)
            canvas.drawText(if (isHit) "VELUM" else "VELADHA", 36f, 165f, statusPaint)

            if (!locked) {
                canvas.drawCircle(strikerX, strikerY, 22f, handlePaint)
                canvas.drawCircle(coinX, coinY, 22f, handlePaint)
                canvas.drawCircle(pocketX, pocketY, 22f, handlePaint)

                canvas.drawText("STRIKER", strikerX - 48f, strikerY + 52f, labelPaint)
                canvas.drawText("COIN", coinX - 30f, coinY - 38f, labelPaint)
                canvas.drawText("POCKET", pocketX - 44f, pocketY - 38f, labelPaint)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (locked) return false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    val dS = hypot(event.x - strikerX, event.y - strikerY)
                    val dC = hypot(event.x - coinX, event.y - coinY)
                    val dP = hypot(event.x - pocketX, event.y - pocketY)
                    activeHandle = when {
                        dS <= dC && dS <= dP -> 0
                        dC <= dP -> 1
                        else -> 2
                    }
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    when (activeHandle) {
                        0 -> { strikerX = event.x; strikerY = event.y }
                        1 -> { coinX = event.x; coinY = event.y }
                        2 -> { pocketX = event.x; pocketY = event.y }
                    }
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }
}
