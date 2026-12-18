package com.almaateeq.hasiba

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.animation.OvershootInterpolator
import android.widget.*
import java.math.BigDecimal
import java.math.MathContext

/** الوجه الظاهر: آلة حاسبة مبسطة. الرمز السري ثم «=» يفتح الخزنة */
class CalculatorActivity : Activity() {
    private lateinit var store: Store
    private lateinit var exprView: TextView
    private lateinit var resultView: TextView
    private var expr = ""
    private var justEvaluated = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        InAppUpdates.attach(this)
        store = Store(this)
        val root = FrameLayout(this)
        root.addView(GlowBackground(this, lasers = false))
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(context, 16f), Ui.dp(context, 24f), Ui.dp(context, 16f), Ui.dp(context, 20f))
        }
        root.addView(col, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        // الشاشة: الأرقام دائمًا من اليسار إلى اليمين كما في أي حاسبة
        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.BOTTOM
            layoutDirection = LinearLayout.LAYOUT_DIRECTION_LTR
            background = Ui.round(Ui.CARD, 24f, context, 0x33F2B632)
            setPadding(Ui.dp(context, 20f), Ui.dp(context, 16f), Ui.dp(context, 20f), Ui.dp(context, 16f))
        }
        exprView = Ui.text(this, "", 22f, Ui.MUTED).apply { gravity = Gravity.END; maxLines = 2 }
        resultView = Ui.text(this, "0", 54f, Ui.TEXT, true).apply {
            gravity = Gravity.END; maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(24, 58, 2, android.util.TypedValue.COMPLEX_UNIT_SP)
        }
        screen.addView(exprView, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        screen.addView(resultView, LinearLayout.LayoutParams(MATCH_PARENT, Ui.dp(this, 72f)))
        col.addView(screen, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        val keys = listOf(
            listOf("C", "⌫", "%", "÷"),
            listOf("7", "8", "9", "×"),
            listOf("4", "5", "6", "−"),
            listOf("1", "2", "3", "+"),
            listOf("00", "0", ".", "=")
        )
        val pad = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = LinearLayout.LAYOUT_DIRECTION_LTR }
        var delay = 0L
        for (row in keys) {
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (k in row) {
                val key = key(k)
                r.addView(key, LinearLayout.LayoutParams(0, Ui.dp(this, 72f), 1f).apply {
                    val m = Ui.dp(this@CalculatorActivity, 5f); setMargins(m, m, m, m)
                })
                Ui.popIn(key, delay); delay += 22
            }
            pad.addView(r)
        }
        col.addView(pad, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Ui.dp(this@CalculatorActivity, 14f) })
        setContentView(root)

        if (!store.hasCode) root.post { CodeDialog.show(this, "أنشئ رمز الخزنة", store) {} }
    }

    private fun key(k: String): TextView {
        val op = k in listOf("÷", "×", "−", "+", "%")
        val fn = k == "C" || k == "⌫"
        return TextView(this).apply {
            text = k; gravity = Gravity.CENTER; textSize = if (k.length > 1 && k != "00") 20f else 28f
            typeface = Ui.bold(context)
            when {
                k == "=" -> { setTextColor(Ui.INK); background = Ui.round(Ui.GOLD, 22f, context) }
                op -> { setTextColor(Ui.GOLD); background = Ui.round(0x26F2B632, 22f, context, 0x66F2B632) }
                fn -> { setTextColor(Ui.RED); background = Ui.round(0x1FEF4444, 22f, context, 0x55EF4444) }
                else -> { setTextColor(Ui.TEXT); background = Ui.round(0xD92A1D12.toInt(), 22f, context, 0x22F2B632) }
            }
            isClickable = true
            Ui.press(this, .92f)
            setOnClickListener { performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onKey(k) }
        }
    }

    private fun onKey(k: String) {
        val ops = "+−×÷"
        when (k) {
            "C" -> { expr = ""; justEvaluated = false }
            "⌫" -> { expr = expr.dropLast(1); justEvaluated = false }
            "=" -> { equals(); return }
            in listOf("+", "−", "×", "÷") -> {
                justEvaluated = false
                if (expr.isEmpty()) { if (k == "−") expr = "−" }
                else if (expr.last() in ops) expr = expr.dropLast(1) + k
                else expr += k
            }
            "%" -> if (expr.isNotEmpty() && (expr.last().isDigit())) expr += "%"
            "." -> {
                if (justEvaluated) { expr = ""; justEvaluated = false }
                val lastNum = expr.takeLastWhile { it.isDigit() || it == '.' }
                if (!lastNum.contains('.')) expr += if (lastNum.isEmpty()) "0." else "."
            }
            else -> {
                if (justEvaluated) { expr = ""; justEvaluated = false }
                if (expr.length < 40) expr += k
            }
        }
        render(preview = true)
    }

    private fun equals() {
        // المفتاح السري: أرقام فقط ثم «=»
        if (store.hasCode && expr.length in 4..12 && expr.all { it.isDigit() } && store.check(expr)) {
            expr = ""; render(false)
            startActivity(Intent(this, VaultActivity::class.java))
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
            return
        }
        if (expr.isEmpty()) return
        val v = Calc.eval(expr)
        exprView.text = expr
        if (v == null) { resultView.text = "خطأ"; resultView.setTextColor(Ui.RED); expr = ""; return }
        resultView.setTextColor(Ui.TEXT)
        expr = Calc.format(v).replace('-', '−'); justEvaluated = true
        resultView.text = expr
        resultView.scaleX = .9f; resultView.scaleY = .9f
        resultView.animate().scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(OvershootInterpolator(3f)).start()
    }

    private fun render(preview: Boolean) {
        resultView.setTextColor(Ui.TEXT)
        resultView.text = if (expr.isEmpty()) "0" else expr
        val v = if (preview && expr.any { it in "+−×÷%" }) Calc.eval(expr) else null
        exprView.text = if (v != null) "= " + Calc.format(v) else ""
    }

}

/** محرك الحساب: جمع وطرح وضرب وقسمة ونسبة مئوية بترتيب العمليات */
object Calc {
    fun eval(s: String): Double? = try {
        val src = s.replace('×', '*').replace('÷', '/').replace('−', '-').trimEnd('+', '-', '*', '/')
        if (src.isEmpty()) null else Parser(src).run().takeIf { it.isFinite() }
    } catch (e: Exception) { null }

    fun format(v: Double): String {
        if (v == Math.rint(v) && kotlin.math.abs(v) < 1e15) return v.toLong().toString()
        return BigDecimal(v).round(MathContext(12)).stripTrailingZeros().toPlainString()
    }

    private class Parser(val s: String) {
        var i = 0
        fun run(): Double { val v = expr(); if (i != s.length) throw IllegalArgumentException(); return v }
        fun expr(): Double {
            var v = term()
            while (i < s.length && (s[i] == '+' || s[i] == '-')) { val o = s[i++]; val r = term(); v = if (o == '+') v + r else v - r }
            return v
        }
        fun term(): Double {
            var v = factor()
            while (i < s.length && (s[i] == '*' || s[i] == '/')) {
                val o = s[i++]; val r = factor()
                if (o == '/' && r == 0.0) throw ArithmeticException()
                v = if (o == '*') v * r else v / r
            }
            return v
        }
        fun factor(): Double {
            var neg = false
            while (i < s.length && s[i] == '-') { neg = !neg; i++ }
            val st = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            if (st == i) throw IllegalArgumentException()
            var v = s.substring(st, i).toDouble()
            while (i < s.length && s[i] == '%') { v /= 100.0; i++ }
            return if (neg) -v else v
        }
    }
}
