package com.almaateeq.hasiba

import android.app.Activity
import android.os.Bundle
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.view.Gravity

/** عارض صور الخزنة: اسحب يمينًا ويسارًا للتنقل */
class PhotoActivity : Activity() {
    private lateinit var img: ImageView
    private lateinit var counter: TextView
    private var files = emptyList<java.io.File>()
    private var i = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        files = (Store(this).photosDir.listFiles()?.toList() ?: emptyList()).sortedByDescending { it.lastModified() }
        if (files.isEmpty()) { finish(); return }
        i = intent.getIntExtra("index", 0).coerceIn(0, files.size - 1)
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()) }
        img = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        root.addView(img)
        counter = Ui.text(this, "", 14f, Ui.MUTED).apply { setPadding(0, Ui.dp(context, 18f), 0, 0) }
        root.addView(counter, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        setContentView(root)
        var downX = 0f; var downY = 0f
        img.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y }
                MotionEvent.ACTION_UP -> {
                    val dx = e.x - downX; val dy = e.y - downY
                    if (kotlin.math.abs(dx) > Ui.dp(this, 60f) && kotlin.math.abs(dx) > kotlin.math.abs(dy)) go(if (dx < 0) 1 else -1)
                }
            }
            true
        }
        show(0)
    }

    private fun go(d: Int) {
        val n = i + d
        if (n !in files.indices) return
        i = n; show(d)
    }

    private fun show(d: Int) {
        val w = resources.displayMetrics.widthPixels
        img.setImageBitmap(VaultActivity.decode(files[i], w))
        counter.text = "${i + 1} / ${files.size}"
        if (d != 0) { img.translationX = d * w * .3f; img.alpha = 0f; img.animate().translationX(0f).alpha(1f).setDuration(240).start() }
        else Ui.popIn(img)
    }

    override fun onStop() {
        super.onStop()
        if (!isFinishing) VaultActivity.lockRequested = true
        finish()
    }
}
