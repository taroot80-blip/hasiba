package com.almaateeq.hasiba

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.DragEvent
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.*
import java.util.concurrent.Executors

/** الحاضنة المعزولة: تعمل داخل المساحة المعزولة، ولا تُفتح إلا من الحاسبة بعد الرمز */
class IsolatedVaultActivity : Activity() {
    private lateinit var content: FrameLayout
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val t = ProfileMode.token(this)
        if (t == null || intent.getStringExtra("token") != t) { finish(); return }
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        val root = FrameLayout(this).apply { layoutDirection = View.LAYOUT_DIRECTION_RTL }
        root.addView(GlowBackground(this))
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(context, 16f), Ui.dp(context, 18f), Ui.dp(context, 16f), Ui.dp(context, 12f))
        }
        root.addView(col)
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(Ui.text(this, "الحاضنة المعزولة", 26f, Ui.GOLD, true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        head.addView(Ui.button(this, "أقفل", primary = false) { finish() })
        col.addView(head)
        content = FrameLayout(this)
        col.addView(content, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = Ui.dp(this@IsolatedVaultActivity, 12f) })
        setContentView(root)
        Ui.popIn(col)
    }

    override fun onResume() { super.onResume(); reload() }

    private fun reload() {
        if (isFinishing) return
        io.execute {
            ProfileMode.freezeAll(this)
            val vault = ProfileMode.vaultApps(this)
            val phone = ProfileMode.phoneApps(this)
            main.post { if (!isFinishing) render(vault, phone) }
        }
    }

    override fun onStop() { super.onStop(); finish() }

    private fun render(vault: List<AppEntry>, phone: List<AppEntry>) {
        content.removeAllViews()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dp(context, 10f); setPadding(p, p, p, p); background = boxBg(false)
        }
        box.addView(Ui.text(this, if (vault.isEmpty()) "الحاضنة فارغة. ثبّت تطبيقًا من Google Play بالزر أدناه، فيبقى هنا وحده."
            else "تطبيقات مجمّدة لا أثر لها على الهاتف. اضغط أيقونة لتشغيلها.", 13f, Ui.MUTED).apply {
            gravity = Gravity.CENTER; setPadding(0, 0, 0, Ui.dp(context, 8f))
        })
        box.addView(grid(vault, inVault = true), LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        box.addView(Ui.button(this, "ثبّت تطبيقًا من Google Play داخل الحاضنة") { openPlay() },
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Ui.dp(this@IsolatedVaultActivity, 8f) })
        box.setOnDragListener(drop(box))
        col.addView(box, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1.4f))

        if (phone.isNotEmpty()) {
            val sec = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                val p = Ui.dp(context, 10f); setPadding(p, p, p, p)
                background = Ui.round(Ui.CARD, 22f, context, 0x22F2B632)
            }
            sec.addView(Ui.text(this, "تطبيقات الهاتف: اسحب أيقونة إلى الحاضنة لتدخلها نسخة منه", 13f, Ui.MUTED)
                .apply { setPadding(0, 0, 0, Ui.dp(context, 8f)) })
            sec.addView(grid(phone, inVault = false), LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            col.addView(sec, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = Ui.dp(this@IsolatedVaultActivity, 12f) })
        }
        content.addView(col)
    }

    private fun boxBg(active: Boolean) = GradientDrawable().apply {
        setColor(if (active) 0x40F2B632 else 0x1AF2B632)
        cornerRadius = Ui.dp(this@IsolatedVaultActivity, 22f).toFloat()
        setStroke(Ui.dp(this@IsolatedVaultActivity, if (active) 3f else 2f), Ui.GOLD,
            Ui.dp(this@IsolatedVaultActivity, 10f).toFloat(), Ui.dp(this@IsolatedVaultActivity, if (active) 0f else 6f).toFloat())
    }

    private fun grid(list: List<AppEntry>, inVault: Boolean) = GridView(this).apply {
        numColumns = 4; verticalSpacing = Ui.dp(context, 8f); horizontalSpacing = Ui.dp(context, 8f)
        selector = android.graphics.drawable.ColorDrawable(0); isVerticalScrollBarEnabled = false
        adapter = SimpleAdapter(list.size) { pos -> Ui.tile(this@IsolatedVaultActivity, list[pos].icon, list[pos].label) }
        setOnItemClickListener { _, _, pos, _ ->
            if (inVault) list[pos].launch(this@IsolatedVaultActivity) else toast("اضغط مطولًا واسحبها إلى الحاضنة")
        }
        setOnItemLongClickListener { _, v, pos, _ ->
            val a = list[pos]
            if (inVault) {
                Ui.dialog(this@IsolatedVaultActivity).setTitle(a.label).setItems(arrayOf("احذفه من الحاضنة")) { _, _ ->
                    try { com.almaateeq.hasiba.ProfileMode.dpm(context).setApplicationHidden(ProfileMode.admin(context), a.component.packageName, false) } catch (_: Exception) {}
                    startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", a.component.packageName, null)))
                }.show()
            } else {
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                v.startDragAndDrop(ClipData.newPlainText("app", a.component.packageName), View.DragShadowBuilder(v), a.component.packageName, 0)
                v.animate().alpha(.35f).setDuration(120).start()
            }
            true
        }
        Ui.gridEntrance(this)
    }

    private fun drop(target: LinearLayout) = View.OnDragListener { _, e ->
        val pkg = e.localState as? String
        when (e.action) {
            DragEvent.ACTION_DRAG_STARTED -> pkg != null
            DragEvent.ACTION_DRAG_ENTERED -> { target.background = boxBg(true); target.animate().scaleX(1.03f).scaleY(1.03f).setDuration(160).start(); true }
            DragEvent.ACTION_DRAG_EXITED -> { target.background = boxBg(false); target.animate().scaleX(1f).scaleY(1f).setDuration(160).start(); true }
            DragEvent.ACTION_DROP -> {
                if (pkg == null) false else {
                    val ok = ProfileMode.moveIn(this, pkg)
                    if (ok) Ui.dialog(this).setTitle("دخل الحاضنة")
                        .setMessage("صارت له نسخة مجمّدة داخل الحاضنة. احذف نسخته الخارجية من الهاتف لتختفي أيقونتها من الشاشة، فتبقى نسخته هنا وحدها.")
                        .setPositiveButton("حسنًا", null).show()
                    else toast("تعذّر إدخاله")
                    reload(); true
                }
            }
            DragEvent.ACTION_DRAG_ENDED -> {
                target.background = boxBg(false); target.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
                if (!e.result) reload(); true
            }
            else -> true
        }
    }

    private fun openPlay() {
        try { ProfileMode.dpm(this).setApplicationHidden(ProfileMode.admin(this), ProfileMode.PLAY, false) } catch (_: Exception) {}
        val i = packageManager.getLaunchIntentForPackage(ProfileMode.PLAY)
        if (i == null) { toast("متجر Google Play غير متاح داخل الحاضنة"); return }
        toast("ما تثبّته الآن يُجمَّد داخل الحاضنة")
        startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
