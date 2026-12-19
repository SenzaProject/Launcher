package com.senzaproject.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/** Layanan aksesibilitas minimal: hanya dipakai untuk aksi global (kunci layar, panel notifikasi). */
class LockService : AccessibilityService() {
    companion object {
        @Volatile var instance: LockService? = null
    }

    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
