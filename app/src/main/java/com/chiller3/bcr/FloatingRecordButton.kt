package com.chiller3.bcr

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.TextView
import kotlin.math.abs

class FloatingRecordButton(
    private val context: Context,
    private val onTap: () -> Unit,
    private val onLongPress: () -> Unit,
) {
    enum class State {
        IDLE,
        RECORDING,
        PAUSED,
    }

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var buttonView: TextView? = null
    private var currentState = State.IDLE
    private var pendingLongPress: Runnable? = null

    @SuppressLint("ClickableViewAccessibility")
    fun show(state: State) {
        if (!Settings.canDrawOverlays(context)) return

        if (buttonView != null) {
            setState(state)
            return
        }

        val dp = { v: Int ->
            TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics
            ).toInt()
        }

        val view = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            gravity = Gravity.CENTER
            width = dp(52)
            height = dp(52)
            elevation = dp(6).toFloat()
        }
        applyVisualState(view, state)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(16)
            y = dp(260)
        }

        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        var longPressed = false
        val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()

        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    longPressed = false

                    cancelLongPress()
                    if (currentState != State.IDLE) {
                        val runnable = Runnable {
                            longPressed = true
                            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            onLongPress()
                        }
                        pendingLongPress = runnable
                        mainHandler.postDelayed(runnable, longPressTimeout)
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (touchX - event.rawX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        moved = true
                        cancelLongPress()
                        params.x = initX + dx
                        params.y = initY + dy
                        windowManager.updateViewLayout(view, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    cancelLongPress()
                    if (!moved && !longPressed) {
                        onTap()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    cancelLongPress()
                    true
                }
                else -> false
            }
        }

        runCatching {
            windowManager.addView(view, params)
            buttonView = view
        }
    }

    fun setState(state: State) {
        currentState = state
        buttonView?.let { applyVisualState(it, state) }
    }

    fun hide() {
        cancelLongPress()
        buttonView?.let {
            runCatching { windowManager.removeView(it) }
        }
        buttonView = null
        currentState = State.IDLE
    }

    private fun cancelLongPress() {
        pendingLongPress?.let { mainHandler.removeCallbacks(it) }
        pendingLongPress = null
    }

    private fun applyVisualState(view: TextView, state: State) {
        currentState = state
        when (state) {
            State.IDLE -> {
                view.text = "REC"
                view.background = createCircleBg(Color.parseColor("#CC333333"))
            }
            State.RECORDING -> {
                view.text = "● 录"
                view.background = createCircleBg(Color.parseColor("#E6D32F2F"))
            }
            State.PAUSED -> {
                view.text = "❚❚ 暂"
                view.background = createCircleBg(Color.parseColor("#E6EF6C00"))
            }
        }
    }

    private fun createCircleBg(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setStroke(3, Color.parseColor("#66FFFFFF"))
    }
}
