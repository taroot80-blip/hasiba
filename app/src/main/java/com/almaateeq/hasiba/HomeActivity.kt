package com.almaateeq.hasiba

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.*
import java.util.concurrent.Executors

/**
 * الشاشة الرئيسية البديلة للهاتف: تعرض كل التطبيقات ما عدا المخفية في الخزنة.
 * حين تُختار شاشةً رئيسية افتراضية تختفي أيقونات المخفي من الهاتف كله.
 */
class HomeActivity : Activity() {
    private lateinit var store: Store
    private lateinit var grid: GridView
    private var all: List<AppEntry> = emptyList()
    private var query = ""
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var first = true

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { load() }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        store = Store(this)
        val root = FrameLayout(this).apply { layoutDirection = View.LAYOUT_DIRECTION_RTL }
        root.addView(GlowBackground(this))
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(context, 16f), Ui.dp(context, 30f), Ui.dp(context, 16f), Ui.dp(context, 8f))
        }
        root.addView(col)

        val clock = TextClock(this).apply {
            format12Hour = "h:mm"; format24Hour = "HH:mm"; textSize = 64f; setTextColor(Ui.TEXT)
            typeface = Ui.bold(context); gravity = Gravity.CENTER
        }
        val date = TextClock(this).apply {
            format12Hour = "EEEE، d MMMM"; format24Hour = "EEEE، d MMMM"; textSize = 16f; setTextColor(Ui.GOLD)
            typeface = Ui.reg(context); gravity = Gravity.CENTER
        }
        col.addView(clock, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        col.addView(date, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        Ui.popIn(clock); Ui.popIn(date, 80)

        val search = EditText(this).apply {
            hint = "ابحث عن تطبيق"; textSize = 16f; typeface = Ui.reg(context)
            setTextColor(Ui.TEXT); setHintTextColor(Ui.MUTED); isSingleLine = true
            background = Ui.round(Ui.CARD, 16f, context, 0x44F2B632)
            setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 16f), 0)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { query = s.toString().trim(); render(false) }
            })
        }
        col.addView(search, LinearLayout.LayoutParams(MATCH_PARENT, Ui.dp(this, 50f)).apply {
            topMargin = Ui.dp(this@HomeActivity, 20f); bottomMargin = Ui.dp(this@HomeActivity, 14f)
        })

        grid = GridView(this).apply {
            numColumns = 4; verticalSpacing = Ui.dp(context, 10f); horizontalSpacing = Ui.dp(context, 10f)
            selector = android.graphics.drawable.ColorDrawable(0); isVerticalScrollBarEnabled = false
        }
        col.addView(grid, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        setContentView(root)

        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED); addDataScheme("package")
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(pkgReceiver, f, Context.RECEIVER_EXPORTED)
        else registerReceiver(pkgReceiver, f)
    }

    override fun onResume() { super.onResume(); load() }
    override fun onDestroy() { try { unregisterReceiver(pkgReceiver) } catch (_: Exception) {}; super.onDestroy() }

    @Deprecated("Activity API")
    override fun onBackPressed() { /* الشاشة الرئيسية لا تُغلق */ }

    private fun load() {
        io.execute {
            val list = AppRepo.load(this)
            store.absorbNew(this, list)
            main.post { all = list; render(first); first = false }
        }
    }

    private fun normalize(s: String) = s.lowercase().replace('ى', 'ي').replace('ة', 'ه').replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")

    private fun render(animate: Boolean) {
        val hidden = store.hidden
        val q = normalize(query)
        val shown = all.filter { it.key !in hidden && (q.isEmpty() || normalize(it.label).contains(q)) }
        grid.adapter = SimpleAdapter(shown.size) { pos -> Ui.tile(this, shown[pos].icon, shown[pos].label) }
        grid.setOnItemClickListener { _, _, pos, _ -> shown[pos].launch(this) }
        grid.setOnItemLongClickListener { _, _, pos, _ ->
            val a = shown[pos]
            Ui.dialog(this).setTitle(a.label).setItems(arrayOf("معلومات التطبيق", "إلغاء التثبيت")) { _, w ->
                val uri = Uri.fromParts("package", a.component.packageName, null)
                startActivity(if (w == 0) Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri) else Intent(Intent.ACTION_DELETE, uri))
            }.show()
            true
        }
        if (animate) { Ui.gridEntrance(grid); grid.scheduleLayoutAnimation() }
    }
}
