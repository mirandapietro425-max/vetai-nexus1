package com.pietro.ninaassistant

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

class OverlayService : Service() {
    private var wm: WindowManager? = null; private var bubble: TextView? = null
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onCreate() { super.onCreate(); wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val v = TextView(this).apply { text = "N"; textSize = 23f; gravity = Gravity.CENTER; setTextColor(-1); setBackgroundColor(0xFF6750A4.toInt()); elevation = 12f
            setOnClickListener { packageManager.getLaunchIntentForPackage(packageName)?.also { it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(it) } }
            setOnLongClickListener { stopSelf(); true }
        }
        bubble = v; val p = WindowManager.LayoutParams(58,58,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.END; x=20; y=180 }
        try { wm?.addView(v,p) } catch (_: Exception) { stopSelf() }
    }
    override fun onDestroy() { bubble?.let { try { wm?.removeView(it) } catch (_: Exception) {} }; bubble=null; super.onDestroy() }
}
