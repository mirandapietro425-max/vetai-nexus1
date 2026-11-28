package com.pietro.ninaassistant

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import kotlin.math.abs

class OverlayService : Service() {
    private var wm: WindowManager? = null
    private var bubble: TextView? = null
    private var params: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val layout = WindowManager.LayoutParams(
            58, 58,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 20
            y = 180
        }
        val view = TextView(this).apply {
            text = "N"
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF6750A4.toInt())
            elevation = 12f
            contentDescription = "Abrir Nina; toque para abrir, arraste para mover, pressione e segure para esconder"
            setOnClickListener {
                packageManager.getLaunchIntentForPackage(packageName)?.also {
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(it)
                }
            }
            setOnLongClickListener { stopSelf(); true }
            var downX = 0f
            var downY = 0f
            var originX = 0
            var originY = 0
            var moved = false
            setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.rawX
                        downY = event.rawY
                        originX = layout.x
                        originY = layout.y
                        moved = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - downX).toInt()
                        val dy = (event.rawY - downY).toInt()
                        if (abs(dx) > 5 || abs(dy) > 5) moved = true
                        layout.x = (originX - dx).coerceAtLeast(0)
                        layout.y = (originY + dy).coerceAtLeast(0)
                        try { wm?.updateViewLayout(this, layout) } catch (_: Exception) {}
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) performClick()
                        true
                    }
                    else -> true
                }
            }
        }
        bubble = view
        params = layout
        try { wm?.addView(view, layout) } catch (_: Exception) { stopSelf() }
    }

    override fun onDestroy() {
        bubble?.let { try { wm?.removeView(it) } catch (_: Exception) {} }
        bubble = null
        params = null
        super.onDestroy()
    }
}
