package com.almaateeq.hasiba

import android.app.Activity
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.drawable.GradientDrawable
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
import android.view.DragEvent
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
            store.absorbNew(this, all)
            main.post { if (!isFinishing) { apps = all; if (tab == 0) appsTab() } }
        }
    }

    private fun appsTab() {
        content.removeAllViews()
        val hidden = store.hidden
        val inVault = apps.filter { it.key in hidden }
        val onPhone = apps.filter { it.key !in hidden }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // المساحة المعزولة: الإخفاء التام
        val iso = ProfileMode.existsFromParent(this)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dp(context, 12f); setPadding(p, p, p, p)
            background = Ui.round(Ui.CARD, 20f, context, 0x66F2B632)
        }
        card.addView(Ui.text(this, if (iso) "المساحة المعزولة جاهزة: ما فيها مجمّد ولا أثر له على الهاتف."
            else "للإخفاء التام أنشئ المساحة المعزولة: ما تثبّته فيها لا تظهر له أيقونة على الهاتف أبدًا.", 14f, Ui.TEXT)
            .apply { setPadding(0, 0, 0, Ui.dp(context, 8f)) })
        card.addView(Ui.button(this, if (iso) "افتح الحاضنة المعزولة" else "أنشئ المساحة المعزولة") {
            if (iso) startActivity(Intent(ProfileMode.OPEN).putExtra("token", store.isoToken)) else createIsolated()
        })
        Ui.popIn(card)
        col.addView(card, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = Ui.dp(this@VaultActivity, 12f) })

        // الحاضنة: مربع يتلقى الأيقونات المسحوبة إليه
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dp(context, 10f); setPadding(p, p, p, p)
            background = incubatorBg(false)
        }
        box.addView(Ui.text(this, "الحاضنة", 18f, Ui.GOLD, true).apply { gravity = Gravity.CENTER })
        box.addView(Ui.text(this, if (inVault.isEmpty()) "اسحب أيقونة أي تطبيق من الأسفل وأفلتها هنا ليختفي من الهاتف"
            else "اضغط للتشغيل، أو اسحب الأيقونة إلى الأسفل لتعيدها إلى الهاتف", 13f, Ui.MUTED).apply {
            gravity = Gravity.CENTER; setPadding(0, Ui.dp(context, 2f), 0, Ui.dp(context, 8f))
        })
        val vaultGrid = appGrid(inVault, fromVault = true)
        box.addView(vaultGrid, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        val catching = store.catchSince != 0L && System.currentTimeMillis() - store.catchSince < 3600_000L
        box.addView(Ui.button(this, if (catching) "التثبيت داخل الحاضنة مفعّل: افتح Google Play" else "ثبّت تطبيقًا من Google Play داخل الحاضنة",
            primary = !catching) { installIntoVault() }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@VaultActivity, 8f) })
        box.setOnDragListener(dropListener(intoVault = true, target = box))
        col.addView(box, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        // تطبيقات الهاتف الظاهرة
        val phone = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dp(context, 10f); setPadding(p, p, p, p)
            background = Ui.round(Ui.CARD, 22f, context, 0x22F2B632)
        }
        phone.addView(Ui.text(this, "تطبيقات الهاتف: اضغط مطولًا على الأيقونة واسحبها إلى الحاضنة", 13f, Ui.MUTED)
            .apply { setPadding(0, 0, 0, Ui.dp(context, 8f)) })
        phone.addView(appGrid(onPhone, fromVault = false), LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        phone.setOnDragListener(dropListener(intoVault = false, target = phone))
        col.addView(phone, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = Ui.dp(this@VaultActivity, 12f) })

        content.addView(col)
    }

    private fun createIsolated() {
        val dpm = ProfileMode.dpm(this)
        if (!dpm.isProvisioningAllowed(android.app.admin.DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE)) {
            Ui.dialog(this).setTitle("تعذّر إنشاؤها")
                .setMessage("الهاتف لا يسمح الآن بإنشاء مساحة معزولة. غالبًا توجد على الهاتف مساحة عمل أخرى (مثل «المساحة الخاصة» أو تطبيق نسخ التطبيقات). احذفها من الإعدادات ثم أعد المحاولة.")
                .setPositiveButton("حسنًا", null).show(); return
        }
        Ui.dialog(this).setTitle("إنشاء المساحة المعزولة")
            .setMessage("سيعرض الهاتف شاشات «ملف العمل»؛ وافق عليها حتى النهاية. ستُنشأ مساحة مستقلة تملكها الحاسبة، وكل تطبيق تثبّته فيها من Google Play يبقى مجمّدًا داخلها، ولا يُفك إلا لحظة تشغيله من الحاضنة.")
            .setPositiveButton("ابدأ") { _, _ ->
                val extras = android.os.PersistableBundle().apply { putString("token", store.isoToken) }
                val i = Intent(android.app.admin.DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE)
                    .putExtra(android.app.admin.DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME, ProfileMode.admin(this))
                    .putExtra(android.app.admin.DevicePolicyManager.EXTRA_PROVISIONING_ADMIN_EXTRAS_BUNDLE, extras)
                    .putExtra(android.app.admin.DevicePolicyManager.EXTRA_PROVISIONING_SKIP_ENCRYPTION, true)
                busy = true
                try { startActivityForResult(i, 9) } catch (e: Exception) { busy = false; toast("تعذّر بدء الإنشاء") }
            }
            .setNegativeButton("إلغاء", null).show()
    }

    private fun installIntoVault() {
        val play = packageManager.getLaunchIntentForPackage("com.android.vending")
        if (play == null) { toast("متجر Google Play غير موجود على هذا الهاتف"); return }
        if (store.catchSince == 0L || System.currentTimeMillis() - store.catchSince > 3600_000L) store.catchSince = System.currentTimeMillis()
        Ui.dialog(this).setTitle("التثبيت داخل الحاضنة")
            .setMessage("كل تطبيق تثبّته من Google Play خلال الساعة القادمة يدخل الحاضنة تلقائيًا، ولا تظهر أيقونته على شاشة الهاتف. بعد التثبيت ارجع إلى الحاسبة وافتح الخزنة لتجده هنا.")
            .setPositiveButton("افتح Google Play") { _, _ -> startActivity(play.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .setNegativeButton("أوقف التثبيت داخلها") { _, _ -> store.catchSince = 0L; appsTab() }
            .show()
    }

    private fun incubatorBg(active: Boolean) = GradientDrawable().apply {
        setColor(if (active) 0x40F2B632 else 0x1AF2B632)
        cornerRadius = Ui.dp(this@VaultActivity, 22f).toFloat()
        setStroke(Ui.dp(this@VaultActivity, if (active) 3f else 2f), Ui.GOLD,
            Ui.dp(this@VaultActivity, 10f).toFloat(), Ui.dp(this@VaultActivity, if (active) 0f else 6f).toFloat())
    }

    private fun appGrid(list: List<AppEntry>, fromVault: Boolean) = GridView(this).apply {
        numColumns = 4; verticalSpacing = Ui.dp(context, 8f); horizontalSpacing = Ui.dp(context, 8f)
        selector = android.graphics.drawable.ColorDrawable(0); isVerticalScrollBarEnabled = false
        adapter = SimpleAdapter(list.size) { pos -> Ui.tile(this@VaultActivity, list[pos].icon, list[pos].label) }
        setOnItemClickListener { _, _, pos, _ ->
            if (fromVault) list[pos].launch(this@VaultActivity)
            else toast("اضغط مطولًا واسحبها إلى الحاضنة")
        }
        setOnItemLongClickListener { _, v, pos, _ ->
            v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            val data = ClipData.newPlainText("app", list[pos].key)
            v.startDragAndDrop(data, View.DragShadowBuilder(v), list[pos].key, 0)
            v.animate().alpha(.35f).setDuration(120).start()
            true
        }
        Ui.gridEntrance(this)
    }

    /** استقبال الأيقونة المسحوبة: إلى الحاضنة تُخفى، وإلى الهاتف تُعاد */
    private fun dropListener(intoVault: Boolean, target: View) = View.OnDragListener { _, e ->
        val key = e.localState as? String
        when (e.action) {
            DragEvent.ACTION_DRAG_STARTED -> key != null && ((key in store.hidden) != intoVault)
            DragEvent.ACTION_DRAG_ENTERED -> {
                if (intoVault) target.background = incubatorBg(true)
                target.animate().scaleX(1.03f).scaleY(1.03f).setDuration(160).start(); true
            }
            DragEvent.ACTION_DRAG_EXITED -> {
                if (intoVault) target.background = incubatorBg(false)
                target.animate().scaleX(1f).scaleY(1f).setDuration(160).start(); true
            }
            DragEvent.ACTION_DROP -> {
                if (key == null) false else {
                    if (intoVault) store.hide(key) else store.unhide(key)
                    target.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
                    toast(if (intoVault) "أُخفي في الحاضنة" else "أُعيد إلى الهاتف")
                    main.post {
                        appsTab()
                        if (intoVault && !isDefaultHome(this)) askDefaultHome()
                    }
                    true
                }
            }
            DragEvent.ACTION_DRAG_ENDED -> {
                target.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
                if (!e.result) main.post { if (tab == 0 && !isFinishing) appsTab() }
                true
            }
            else -> true
        }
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
        if (req == 9) {
            toast(if (res == RESULT_OK) "أُنشئت المساحة المعزولة" else "لم تكتمل المساحة المعزولة")
            if (tab == 0) main.postDelayed({ if (!isFinishing) appsTab() }, 1500)
            return
        }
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
