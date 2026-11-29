package com.almaateeq.hasiba

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Settings
import android.text.InputType
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.*
import java.io.File
import java.util.concurrent.Executors

/** الخزنة: التطبيقات المخفية والصور الخاصة والإعدادات */
class VaultActivity : Activity() {
    private lateinit var store: Store
    private lateinit var content: FrameLayout
    private val tabs = mutableListOf<TextView>()
    private var tab = 0
    private var busy = false
    private var apps: List<AppEntry> = emptyList()
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        store = Store(this)
        val root = FrameLayout(this).apply { layoutDirection = View.LAYOUT_DIRECTION_RTL }
        root.addView(GlowBackground(this))
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(context, 16f), Ui.dp(context, 18f), Ui.dp(context, 16f), Ui.dp(context, 12f))
        }
        root.addView(col)

        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(Ui.text(this, "الخزنة", 30f, Ui.GOLD, true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        head.addView(Ui.button(this, "أقفل", primary = false) { finish() })
        col.addView(head)

        val bar = LinearLayout(this).apply {
            setPadding(Ui.dp(context, 4f), Ui.dp(context, 4f), Ui.dp(context, 4f), Ui.dp(context, 4f))
            background = Ui.round(Ui.CARD, 18f, context, 0x33F2B632)
        }
        listOf("التطبيقات", "الصور", "الإعدادات").forEachIndexed { i, s ->
            val t = Ui.text(this, s, 15f, Ui.TEXT, true).apply {
                gravity = Gravity.CENTER; minHeight = Ui.dp(context, 46f); isClickable = true
                setOnClickListener { show(i) }; Ui.press(this, .96f)
            }
            tabs += t; bar.addView(t, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        col.addView(bar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Ui.dp(this@VaultActivity, 12f) })

        content = FrameLayout(this)
        col.addView(content, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = Ui.dp(this@VaultActivity, 14f) })
        setContentView(root)
        Ui.popIn(col)
        show(0)
    }

    override fun onResume() {
        super.onResume(); busy = false
        if (lockRequested) { lockRequested = false; finish(); return }
        if (tab == 0) loadApps()
    }

    /** أي خروج من الخزنة يقفلها */
    override fun onStop() { super.onStop(); if (!busy) finish() }

    private fun show(i: Int) {
        tab = i
        tabs.forEachIndexed { k, t ->
            t.setTextColor(if (k == i) Ui.INK else Ui.TEXT)
            t.background = if (k == i) Ui.round(Ui.GOLD, 14f, this) else null
        }
        content.removeAllViews()
        when (i) { 0 -> loadApps(); 1 -> photosTab(); else -> settingsTab() }
    }

    // ───────── التطبيقات ─────────
    private fun loadApps() {
        io.execute {
            val all = AppRepo.load(this).filter { it.component.packageName != packageName }
            main.post { if (!isFinishing) { apps = all; if (tab == 0) appsTab() } }
        }
    }

    private fun appsTab() {
        content.removeAllViews()
        val hidden = store.hidden
        val inVault = apps.filter { it.key in hidden }
        val grid = GridView(this).apply {
            numColumns = 4; verticalSpacing = Ui.dp(context, 10f); horizontalSpacing = Ui.dp(context, 10f)
            selector = android.graphics.drawable.ColorDrawable(0); clipToPadding = false
        }
        val addIcon = android.graphics.drawable.ShapeDrawable().apply { paint.color = 0 }
        grid.adapter = SimpleAdapter(inVault.size + 1) { pos ->
            if (pos == inVault.size) Ui.tile(this, null, "أضف تطبيقًا").apply {
                (getChildAt(0) as ImageView).setImageResource(android.R.drawable.ic_input_add)
                (getChildAt(0) as ImageView).setColorFilter(Ui.GOLD)
                background = Ui.round(0x1FF2B632, 18f, context, 0x88F2B632.toInt())
            } else Ui.tile(this, inVault[pos].icon, inVault[pos].label)
        }
        grid.setOnItemClickListener { _, _, pos, _ ->
            if (pos == inVault.size) pickApps() else inVault[pos].launch(this)
        }
        grid.setOnItemLongClickListener { _, _, pos, _ ->
            if (pos < inVault.size) {
                val a = inVault[pos]
                Ui.dialog(this).setTitle(a.label).setItems(arrayOf("أعِده إلى الشاشة الرئيسية")) { _, _ ->
                    store.unhide(a.key); appsTab()
                }.show()
            }
            true
        }
        Ui.gridEntrance(grid)
        if (inVault.isEmpty()) {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            box.addView(Ui.text(this, "الخزنة فارغة. اضغط «أضف تطبيقًا» واختر ما تريد إخفاءه؛ فلا تظهر أيقونته بعد ذلك إلا هنا.", 15f, Ui.MUTED)
                .apply { setPadding(0, 0, 0, Ui.dp(context, 12f)) })
            box.addView(grid, LinearLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            content.addView(box)
        } else content.addView(grid)
    }

    private fun pickApps() {
        val hidden = store.hidden
        val candidates = apps.filter { it.key !in hidden }
        if (candidates.isEmpty()) { Toast.makeText(this, "لا تطبيقات أخرى لإخفائها", Toast.LENGTH_SHORT).show(); return }
        val checked = BooleanArray(candidates.size)
        Ui.dialog(this).setTitle("اختر التطبيقات التي تُخفى في الخزنة")
            .setMultiChoiceItems(candidates.map { it.label }.toTypedArray(), checked) { _, w, c -> checked[w] = c }
            .setPositiveButton("أخفِ المختار") { _, _ ->
                val chosen = candidates.filterIndexed { i, _ -> checked[i] }
                if (chosen.isEmpty()) return@setPositiveButton
                store.hidden = store.hidden + chosen.map { it.key }
                appsTab()
                if (!isDefaultHome(this)) askDefaultHome()
            }
            .setNegativeButton("إلغاء", null).show()
    }

    private fun askDefaultHome() {
        Ui.dialog(this).setTitle("خطوة أخيرة لإخفاء الأيقونات")
            .setMessage("لتختفي أيقونات هذه التطبيقات من شاشة الهاتف، اختر «الآلة الحاسبة» شاشةً رئيسية افتراضية. ستعرض شاشتك كل تطبيقاتك كالمعتاد ما عدا المخفية.")
            .setPositiveButton("افتح الإعداد") { _, _ -> openHomeSettings() }
            .setNegativeButton("لاحقًا", null).show()
    }

    private fun openHomeSettings() {
        try { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        catch (e: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }

    // ───────── الصور ─────────
    private val thumbs = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    private fun photoFiles() = (store.photosDir.listFiles()?.toList() ?: emptyList()).sortedByDescending { it.lastModified() }

    private fun photosTab() {
        content.removeAllViews()
        val files = photoFiles()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(Ui.button(this, "أضف صورًا إلى الخزنة") { pickPhotos() }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        if (files.isEmpty()) {
            col.addView(Ui.text(this, "لا صور بعد. الصور التي تضيفها تُحفظ داخل الخزنة ولا يراها المعرض.", 15f, Ui.MUTED)
                .apply { setPadding(0, Ui.dp(context, 16f), 0, 0) })
            content.addView(col); return
        }
        val size = (resources.displayMetrics.widthPixels - Ui.dp(this, 52f)) / 3
        val grid = GridView(this).apply {
            numColumns = 3; verticalSpacing = Ui.dp(context, 6f); horizontalSpacing = Ui.dp(context, 6f)
            selector = android.graphics.drawable.ColorDrawable(0)
        }
        grid.adapter = SimpleAdapter(files.size) { pos ->
            val f = files[pos]
            ImageView(this).apply {
                layoutParams = AbsListView.LayoutParams(size, size)
                scaleType = ImageView.ScaleType.CENTER_CROP; clipToOutline = true
                background = Ui.round(Ui.CARD, 14f, context)
                Ui.press(this, .95f)
                tag = f.path
                val c = thumbs.get(f.path)
                if (c != null) setImageBitmap(c) else io.execute {
                    val bm = decode(f, size) ?: return@execute
                    thumbs.put(f.path, bm)
                    main.post { if (tag == f.path) setImageBitmap(bm) }
                }
            }
        }
        grid.setOnItemClickListener { _, _, pos, _ ->
            busy = true
            startActivity(Intent(this, PhotoActivity::class.java).putExtra("index", pos))
        }
        grid.setOnItemLongClickListener { _, _, pos, _ ->
            val f = files[pos]
            Ui.dialog(this).setItems(arrayOf("أخرجها إلى معرض الصور", "احذفها نهائيًا")) { _, w ->
                if (w == 0) { if (exportToGallery(this, f)) { f.delete(); toast("أُخرجت إلى المعرض") } else toast("تعذّر إخراجها") }
                else { f.delete(); toast("حُذفت") }
                photosTab()
            }.show()
            true
        }
        Ui.gridEntrance(grid)
        col.addView(grid, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = Ui.dp(this@VaultActivity, 12f) })
        content.addView(col)
    }

    private fun pickPhotos() {
        busy = true
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        startActivityForResult(i, 7)
    }

    @Deprecated("Activity API")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req != 7 || res != RESULT_OK || data == null) return
        val uris = mutableListOf<Uri>()
        data.clipData?.let { cd -> for (k in 0 until cd.itemCount) uris += cd.getItemAt(k).uri }
        if (uris.isEmpty()) data.data?.let { uris += it }
        if (uris.isEmpty()) return
        io.execute {
            var ok = 0
            uris.forEachIndexed { k, u ->
                try {
                    val ext = when (contentResolver.getType(u)) { "image/png" -> "png"; "image/webp" -> "webp"; "image/gif" -> "gif"; else -> "jpg" }
                    val out = File(store.photosDir, "p_${System.currentTimeMillis()}_$k.$ext")
                    contentResolver.openInputStream(u)!!.use { inp -> out.outputStream().use { inp.copyTo(it) } }
                    ok++
                } catch (_: Exception) {}
            }
            main.post {
                toast("أُضيفت $ok صورة إلى الخزنة")
                if (tab == 1) photosTab()
                Ui.dialog(this).setTitle("حذف الأصل؟")
                    .setMessage("الصور ما زالت في معرض الهاتف. هل تحذف النسخ الأصلية منه لتبقى في الخزنة وحدها؟")
                    .setPositiveButton("احذف الأصل") { _, _ ->
                        var fail = 0
                        for (u in uris) try { if (!DocumentsContract.deleteDocument(contentResolver, u)) fail++ } catch (_: Exception) { fail++ }
                        toast(if (fail == 0) "حُذفت الأصول من المعرض" else "تعذّر حذف $fail صورة؛ احذفها من المعرض يدويًا")
                    }
                    .setNegativeButton("أبقِها", null).show()
            }
        }
    }

    // ───────── الإعدادات ─────────
    private fun settingsTab() {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sv = ScrollView(this).apply { addView(col) }
        fun gap() = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Ui.dp(this@VaultActivity, 12f) }
        val def = isDefaultHome(this)
        col.addView(Ui.text(this, if (def) "الشاشة الرئيسية الخاصة بالتطبيق مفعّلة؛ الأيقونات المخفية لا تظهر على شاشة الهاتف."
            else "الشاشة الرئيسية الخاصة بالتطبيق غير مفعّلة؛ لذا ما زالت أيقونات التطبيقات المخفية تظهر على شاشة الهاتف.", 15f,
            if (def) 0xFF22C55E.toInt() else Ui.MUTED).apply {
            background = Ui.round(Ui.CARD, 16f, context, 0x33F2B632); val p = Ui.dp(context, 14f); setPadding(p, p, p, p)
        })
        col.addView(Ui.button(this, if (def) "إعداد الشاشة الرئيسية" else "اجعلها الشاشة الرئيسية") { openHomeSettings() }, gap())
        col.addView(Ui.button(this, "غيّر الرمز السري", primary = false) { CodeDialog.show(this, "رمز جديد للخزنة", store) {} }, gap())
        col.addView(Ui.text(this, "تنبيه: يبقى التطبيق المخفي مثبتًا، ويظهر في قائمة التطبيقات داخل إعدادات الهاتف ومتجر Play، لكن لا أيقونة له على الشاشة.", 13f, Ui.MUTED), gap())
        content.addView(sv)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    companion object {
        @JvmStatic var lockRequested = false
        fun isDefaultHome(c: Context): Boolean {
            val r = c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
            return r?.activityInfo?.packageName == c.packageName
        }

        fun decode(f: File, target: Int): Bitmap? = try {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, o)
            var s = 1
            while (o.outWidth / (s * 2) >= target && o.outHeight / (s * 2) >= target) s *= 2
            val bm = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
            val rot = try {
                when (ExifInterface(f.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f
                }
            } catch (_: Exception) { 0f }
            if (bm != null && rot != 0f) Bitmap.createBitmap(bm, 0, 0, bm.width, bm.height, Matrix().apply { postRotate(rot) }, true) else bm
        } catch (_: Throwable) { null }

        fun exportToGallery(c: Context, f: File): Boolean = try {
            val mime = when (f.extension) { "png" -> "image/png"; "webp" -> "image/webp"; "gif" -> "image/gif"; else -> "image/jpeg" }
            val v = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, f.name); put(MediaStore.Images.Media.MIME_TYPE, mime)
                if (android.os.Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Restored")
            }
            val u = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
            c.contentResolver.openOutputStream(u)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
            true
        } catch (_: Exception) { false }
    }
}

/** محوّل بسيط للشبكات */
class SimpleAdapter(private val n: Int, private val make: (Int) -> View) : BaseAdapter() {
    override fun getCount() = n
    override fun getItem(p: Int): Any = p
    override fun getItemId(p: Int) = p.toLong()
    override fun getView(p: Int, convertView: View?, parent: ViewGroup?): View = make(p)
}

/** نافذة إنشاء الرمز السري أو تغييره */
object CodeDialog {
    fun show(a: Activity, title: String, store: Store, done: () -> Unit) {
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dp(a, 20f); setPadding(p, p / 2, p, 0)
        }
        fun field(h: String) = EditText(a).apply {
            hint = h; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            textSize = 18f; typeface = Ui.reg(a); setTextColor(Ui.TEXT); setHintTextColor(Ui.MUTED)
        }
        val x1 = field("الرمز السري (4 إلى 12 رقمًا)")
        val x2 = field("أعد كتابة الرمز")
        box.addView(Ui.text(a, "لفتح الخزنة: اكتب الرمز في الحاسبة ثم اضغط «=».", 14f, Ui.MUTED))
        box.addView(x1); box.addView(x2)
        val d = Ui.dialog(a).setTitle(title).setView(box).setCancelable(store.hasCode)
            .setPositiveButton("احفظ الرمز", null).apply { if (store.hasCode) setNegativeButton("إلغاء", null) }.create()
        d.setOnShowListener {
            d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val p = x1.text.toString(); val q = x2.text.toString()
                when {
                    p.length !in 4..12 -> x1.error = "اكتب من 4 إلى 12 رقمًا"
                    p != q -> x2.error = "الرمزان مختلفان، أعد كتابته"
                    else -> { store.setCode(p); d.dismiss(); Toast.makeText(a, "حُفظ الرمز", Toast.LENGTH_SHORT).show(); done() }
                }
            }
        }
        d.show()
    }
}
