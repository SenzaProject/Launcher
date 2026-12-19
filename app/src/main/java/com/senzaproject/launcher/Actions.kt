package com.senzaproject.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build

object Actions {
    val options: List<Pair<String, String>> = listOf(
        "none" to "Tidak ada",
        "drawer" to "Buka laci aplikasi",
        "search" to "Cari (laci + papan ketik)",
        "notif" to "Buka panel notifikasi",
        "lock" to "Kunci layar",
        "torch" to "Senter",
        "settings" to "Pengaturan launcher"
    )

    private var torchOn = false

    fun label(code: String): String {
        if (code.startsWith("app:")) {
            val p = code.substring(4)
            return "Buka: " + (AppRepo.apps.firstOrNull { it.pkg == p }?.label ?: p)
        }
        return options.firstOrNull { it.first == code }?.second ?: "Tidak ada"
    }

    fun run(a: MainActivity, code: String) {
        when {
            code == "drawer" -> a.openDrawer(false)
            code == "search" -> a.openDrawer(true)
            code == "notif" -> notif(a)
            code == "lock" -> lock(a)
            code == "torch" -> torch(a)
            code == "settings" -> a.startActivity(Intent(a, SettingsActivity::class.java))
            code.startsWith("app:") -> a.packageManager.getLaunchIntentForPackage(code.substring(4))?.let { a.startActivity(it) }
        }
    }

    private fun lock(a: Context) {
        val s = LockService.instance
        if (s != null && Build.VERSION.SDK_INT >= 28) {
            s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
        } else {
            Ui.toast(a, "Aktifkan layanan Senza di Aksesibilitas dulu")
        }
    }

    private fun notif(a: Context) {
        val s = LockService.instance
        if (s != null) { s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS); return }
        try {
            val sb = a.getSystemService("statusbar")
            sb.javaClass.getMethod("expandNotificationsPanel").invoke(sb)
        } catch (e: Throwable) {
            Ui.toast(a, "Aktifkan layanan Senza di Aksesibilitas untuk panel notifikasi")
        }
    }

    private fun torch(a: Context) {
        try {
            val cm = a.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull {
                val ch = cm.getCameraCharacteristics(it)
                ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    ch.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: return
            torchOn = !torchOn
            cm.setTorchMode(id, torchOn)
        } catch (e: Exception) {
            Ui.toast(a, "Senter tidak tersedia")
        }
    }
}
