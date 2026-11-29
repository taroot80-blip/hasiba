package com.almaateeq.hasiba

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.StateListAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import android.view.animation.GridLayoutAnimationController
import android.view.animation.OvershootInterpolator
import android.view.animation.ScaleAnimation
import android.view.animation.AlphaAnimation
import android.view.animation.AnimationSet
import android.widget.*
import kotlin.math.sin

/** ألوان البصمة وخطوطها */
object Ui {
    const val BG = 0xFF0B0805.toInt()
    const val BG2 = 0xFF2A1D12.toInt()
    const val BG3 = 0xFF1A120B.toInt()
    const val CARD = 0xBF140E09.toInt()
    const val GOLD = 0xFFF2B632.toInt()
    const val INK = 0xFF1A120B.toInt()
    const val TEXT = 0xFFF3EBDD.toInt()
    const val MUTED = 0xFFB9A88F.toInt()
    const val RED = 0xFFEF4444.toInt()
    const val TEAL = 0xFF14B8A6.toInt()

    private var reg: Typeface? = null
    private var bold: Typeface? = null
    fun reg(c: Context): Typeface = reg ?: c.resources.getFont(R.font.tajawal_regular).also { reg = it }
    fun bold(c: Context): Typeface = bold ?: c.resources.getFont(R.font.tajawal_bold).also { bold = it }

    fun dp(c: Context, v: Float): Int = (v * c.resources.displayMetrics.density + 0.5f).toInt()

    fun round(color: Int, radiusDp: Float, c: Context, stroke: Int = 0, strokeDp: Float = 1f) =
        GradientDrawable().apply {
            setColor(color); cornerRadius = dp(c, radiusDp).toFloat()
            if (stroke != 0) setStroke(dp(c, strokeDp), stroke)
        }

    fun text(c: Context, s: String, sp: Float, color: Int = TEXT, b: Boolean = false) = TextView(c).apply {
        text = s; textSize = sp; setTextColor(color); typeface = if (b) bold(c) else reg(c)
    }

    /** ارتداد نابض عند الضغط */
    fun press(v: View, to: Float = 0.95f) {
        val sla = StateListAnimator()
        sla.addState(intArrayOf(android.R.attr.state_pressed), AnimatorSet().apply {
            playTogether(ObjectAnimator.ofFloat(v, "scaleX", to), ObjectAnimator.ofFloat(v, "scaleY", to)); duration = 110
        })
        sla.addState(intArrayOf(), AnimatorSet().apply {
            playTogether(ObjectAnimator.ofFloat(v, "scaleX", 1f), ObjectAnimator.ofFloat(v, "scaleY", 1f))
            duration = 260; interpolator = OvershootInterpolator(3f)
        })
        v.stateListAnimator = sla
    }

    fun button(c: Context, s: String, primary: Boolean = true, onClick: () -> Unit) = TextView(c).apply {
        text = s; textSize = 16f; gravity = Gravity.CENTER; typeface = bold(c)
        minHeight = dp(c, 48f); setPadding(dp(c, 18f), dp(c, 10f), dp(c, 18f), dp(c, 10f))
        if (primary) { setTextColor(INK); background = round(GOLD, 14f, c) }
        else { setTextColor(GOLD); background = round(0x22F2B632, 14f, c, 0x88F2B632.toInt()) }
        isClickable = true; isFocusable = true
        setOnClickListener { onClick() }
        press(this)
    }

    /** دخول متتابع منبثق لعناصر الشبكة */
    fun gridEntrance(g: GridView) {
        val a = AnimationSet(true).apply {
            addAnimation(ScaleAnimation(0.8f, 1f, 0.8f, 1f, ScaleAnimation.RELATIVE_TO_SELF, .5f, ScaleAnimation.RELATIVE_TO_SELF, .5f))
            addAnimation(AlphaAnimation(0f, 1f))
            duration = 380; interpolator = OvershootInterpolator(1.6f)
        }
        g.layoutAnimation = GridLayoutAnimationController(a, .08f, .06f)
    }

    fun popIn(v: View, delay: Long = 0) {
        v.alpha = 0f; v.scaleX = .92f; v.scaleY = .92f
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(delay).setDuration(420)
            .setInterpolator(OvershootInterpolator(1.8f)).start()
    }

    fun dialog(a: Activity) = AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)

    /** بلاطة تطبيق: أيقونة واسمه */
    fun tile(c: Context, icon: Drawable?, label: String): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(c, 4f), dp(c, 10f), dp(c, 4f), dp(c, 8f))
        background = round(CARD, 18f, c, 0x33F2B632)
        addView(ImageView(c).apply { setImageDrawable(icon); id = 1 }, LinearLayout.LayoutParams(dp(c, 50f), dp(c, 50f)))
        addView(text(c, label, 12f).apply {
            id = 2; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; gravity = Gravity.CENTER
            setPadding(0, dp(c, 6f), 0, 0)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        press(this, .93f)
    }
}

/** الخلفية الخافتة الحيّة: تدرّج دافئ، ونقش، وخطوط ليزر ذهبية، وجزيئات لامعة */
class GlowBackground(c: Context, private val lasers: Boolean = true) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pattern = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x14F2B632; strokeWidth = 1.5f }
    private var t = 0f
    private val anim: ValueAnimator? = if (ValueAnimator.areAnimatorsEnabled()) ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 14000; repeatCount = ValueAnimator.INFINITE; interpolator = android.view.animation.LinearInterpolator()
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
    } else null
    private val seeds = List(26) { floatArrayOf(Math.random().toFloat(), Math.random().toFloat(), Math.random().toFloat()) }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim?.start() }
    override fun onDetachedFromWindow() { anim?.cancel(); super.onDetachedFromWindow() }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        p.shader = LinearGradient(0f, 0f, w * .3f, h, intArrayOf(Ui.BG, Ui.BG2, Ui.BG3), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p); p.shader = null
        // لمعة دافئة
        p.shader = RadialGradient(w * .8f, h * .12f, w * .9f, 0x33F2B632, 0x00000000, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p); p.shader = null
        // نقش هندسي: نجوم ثمانية خفيفة
        val s = w / 4f
        var y = s / 2; var row = 0
        while (y < h + s) {
            var x = if (row % 2 == 0) s / 2 else 0f
            while (x < w + s) { star(cv, x, y, s * .32f); x += s }
            y += s * .86f; row++
        }
        if (!lasers) return
        // خطوط ليزر تعبر الخلفية
        for (i in 0 until 3) {
            val k = (t + i / 3f) % 1f
            val yy = -h * .2f + k * h * 1.4f
            p.shader = LinearGradient(0f, yy, w, yy - w * .35f,
                intArrayOf(0x00F2B632, if (i == 1) 0x6614B8A6 else 0x88F2B632.toInt(), 0x00F2B632),
                null, Shader.TileMode.CLAMP)
            p.strokeWidth = Ui.dp(context, 1.4f).toFloat()
            cv.drawLine(0f, yy, w, yy - w * .35f, p)
        }
        p.shader = null
        // جزيئات لامعة
        for (sd in seeds) {
            val a = ((sin((t * 6.283f * 3f) + sd[2] * 6.283f) + 1f) / 2f)
            p.color = Color.argb((a * 150).toInt(), 242, 182, 50)
            cv.drawCircle(sd[0] * w, (sd[1] * h - t * h * .15f + h) % h, 1.2f + sd[2] * 2f, p)
        }
    }

    private fun star(cv: Canvas, cx: Float, cy: Float, r: Float) {
        cv.drawRect(cx - r * .7f, cy - r * .7f, cx + r * .7f, cy + r * .7f, pattern)
        cv.save(); cv.rotate(45f, cx, cy)
        cv.drawRect(cx - r * .7f, cy - r * .7f, cx + r * .7f, cy + r * .7f, pattern)
        cv.restore()
    }
}
