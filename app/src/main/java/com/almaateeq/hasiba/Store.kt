package com.almaateeq.hasiba

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom

/** الرمز السري والتطبيقات المخفية */
class Store(c: Context) {
    private val sp = c.getSharedPreferences("store", Context.MODE_PRIVATE)
    val photosDir: File = File(c.filesDir, "vault_photos").apply { mkdirs() }

    val hasCode get() = sp.contains("hash")

    fun setCode(code: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        sp.edit().putString("salt", salt).putString("hash", hash(salt, code)).apply()
    }

    fun check(code: String): Boolean {
        val salt = sp.getString("salt", null) ?: return false
        return hash(salt, code) == sp.getString("hash", null)
    }

    private fun hash(salt: String, code: String): String =
        MessageDigest.getInstance("SHA-256").digest("$salt:$code".toByteArray()).joinToString("") { "%02x".format(it) }

    var hidden: Set<String>
        get() = HashSet(sp.getStringSet("hidden", emptySet()) ?: emptySet())
        set(v) { sp.edit().putStringSet("hidden", HashSet(v)).apply() }

    fun hide(key: String) { hidden = hidden + key }
    fun unhide(key: String) { hidden = hidden - key }
}

class AppEntry(val label: String, val component: ComponentName, val icon: Drawable) {
    val key: String get() = component.flattenToString()
    fun launch(c: Context) {
        c.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
    }
}

object AppRepo {
    /** كل التطبيقات القابلة للتشغيل، مرتبة بالاسم */
    fun load(c: Context): List<AppEntry> {
        val pm = c.packageManager
        val list = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        return list.map {
            AppEntry(it.loadLabel(pm).toString(), ComponentName(it.activityInfo.packageName, it.activityInfo.name), it.loadIcon(pm))
        }.distinctBy { it.key }.sortedBy { it.label.lowercase() }
    }
}
