package com.almaateeq.hasiba

import android.app.Activity
import android.app.Application
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.*
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle

/**
 * المساحة المعزولة: ملف عمل يملكه التطبيق.
 * تطبيقاتها «مجمّدة» (مخفية من النظام كله) ولا تُفك إلا لحظة تشغيلها من الحاضنة.
 */
object ProfileMode {
    const val OPEN = "com.almaateeq.hasiba.OPEN_ISOLATED"
    const val PLAY = "com.android.vending"

    fun admin(c: Context) = ComponentName(c, AdminReceiver::class.java)
    fun dpm(c: Context): DevicePolicyManager = c.getSystemService(DevicePolicyManager::class.java)
    fun isOwner(c: Context) = dpm(c).isProfileOwnerApp(c.packageName)
    private fun prefs(c: Context) = c.getSharedPreferences("isolated", Context.MODE_PRIVATE)

    /** من الجهة الشخصية: هل المساحة المعزولة موجودة؟ */
    fun existsFromParent(c: Context): Boolean =
        c.packageManager.queryIntentActivities(Intent(OPEN), 0).isNotEmpty()

    fun token(c: Context): String? = prefs(c).getString("token", null)

    /** يجري داخل المساحة بعد إنشائها: يُخفي كل شيء ويفتح الطريق إلى الحاضنة */
    fun setup(c: Context, extras: PersistableBundle?) {
        if (!isOwner(c)) return
        val d = dpm(c); val a = admin(c); val pm = c.packageManager
        extras?.getString("token")?.let { prefs(c).edit().putString("token", it).apply() }
        if (!prefs(c).getBoolean("done", false)) {
            try { d.setProfileName(a, "الخزنة") } catch (_: Exception) {}
            try {
                d.addCrossProfileIntentFilter(a, IntentFilter(OPEN).apply { addCategory(Intent.CATEGORY_DEFAULT) },
                    DevicePolicyManager.FLAG_PARENT_CAN_ACCESS_MANAGED)
            } catch (_: Exception) {}
            val flags = PackageManager.DONT_KILL_APP
            pm.setComponentEnabledSetting(ComponentName(c, IsolatedVaultActivity::class.java), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, flags)
            pm.setComponentEnabledSetting(ComponentName(c, CalculatorActivity::class.java), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, flags)
            pm.setComponentEnabledSetting(ComponentName(c, HomeActivity::class.java), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, flags)
            try { d.enableSystemApp(a, PLAY) } catch (_: Exception) {}
            // جمّد كل ما له أيقونة داخل المساحة، فلا يظهر منها شيء على شاشة الهاتف
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { it.activityInfo.packageName }.distinct().filter { it != c.packageName }
                .forEach { try { d.setApplicationHidden(a, it, true) } catch (_: Exception) {} }
            prefs(c).edit().putBoolean("done", true).apply()
        }
        try { d.setProfileEnabled(a) } catch (_: Exception) {}
    }

    private fun userApps(c: Context, installedHere: Boolean): List<ApplicationInfo> {
        val pm = c.packageManager
        return pm.getInstalledApplications(PackageManager.MATCH_UNINSTALLED_PACKAGES).filter {
            it.packageName != c.packageName && (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 &&
                ((it.flags and ApplicationInfo.FLAG_INSTALLED) != 0) == installedHere
        }
    }

    private fun toEntries(c: Context, list: List<ApplicationInfo>): List<AppEntry> {
        val pm = c.packageManager
        return list.map { AppEntry(it.loadLabel(pm).toString(), ComponentName(it.packageName, ""), it.loadIcon(pm), isolated = true) }
            .sortedBy { it.label.lowercase() }
    }

    /** تطبيقات الحاضنة المعزولة */
    fun vaultApps(c: Context) = toEntries(c, userApps(c, true))

    /** تطبيقات الهاتف الشخصية التي يمكن إدخال نسخة منها إلى المساحة */
    fun phoneApps(c: Context) = toEntries(c, userApps(c, false))

    fun freezeAll(c: Context) {
        if (!isOwner(c)) return
        val d = dpm(c); val a = admin(c)
        (userApps(c, true).map { it.packageName } + PLAY).forEach {
            try { if (!d.isApplicationHidden(a, it)) d.setApplicationHidden(a, it, true) } catch (_: Exception) {}
        }
    }

    /** فك تجميد التطبيق لحظة تشغيله */
    fun launch(c: Context, pkg: String): Boolean {
        try { dpm(c).setApplicationHidden(admin(c), pkg, false) } catch (_: Exception) {}
        val i = c.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
        return true
    }

    /** إدخال نسخة من تطبيق موجود على الهاتف إلى المساحة */
    fun moveIn(c: Context, pkg: String): Boolean {
        if (Build.VERSION.SDK_INT < 28) return false
        return try {
            val ok = dpm(c).installExistingPackage(admin(c), pkg)
            if (ok) dpm(c).setApplicationHidden(admin(c), pkg, true)
            ok
        } catch (_: Exception) { false }
    }
}

class AdminReceiver : DeviceAdminReceiver() {
    @Suppress("DEPRECATION")
    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        ProfileMode.setup(context, intent.getParcelableExtra(DevicePolicyManager.EXTRA_PROVISIONING_ADMIN_EXTRAS_BUNDLE))
    }
}

/** يجيب النظام أثناء إنشاء المساحة وبعده، بلا واجهة */
class ProvisionActivity : Activity() {
    @Suppress("DEPRECATION")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        when (intent?.action) {
            "android.app.action.GET_PROVISIONING_MODE" ->
                setResult(RESULT_OK, Intent().putExtra("android.app.extra.PROVISIONING_MODE", 2 /* PROVISIONING_MODE_MANAGED_PROFILE */))
            else -> {
                ProfileMode.setup(this, intent?.getParcelableExtra(DevicePolicyManager.EXTRA_PROVISIONING_ADMIN_EXTRAS_BUNDLE))
                setResult(RESULT_OK)
            }
        }
        finish()
    }
}

/** داخل المساحة: إطفاء الشاشة أو تثبيت تطبيق جديد يعيد تجميد كل شيء */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        if (!ProfileMode.isOwner(this)) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { ProfileMode.freezeAll(c) }
        }
        val screen = IntentFilter(Intent.ACTION_SCREEN_OFF)
        val pkgs = IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(r, screen, Context.RECEIVER_EXPORTED); registerReceiver(r, pkgs, Context.RECEIVER_EXPORTED)
        } else { registerReceiver(r, screen); registerReceiver(r, pkgs) }
    }
}
