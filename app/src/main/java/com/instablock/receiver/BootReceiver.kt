package com.instablock.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Ensures the accessibility service remains active after device reboot.
 * The AccessibilityService is system-managed and will restart automatically
 * if enabled in settings, but this receiver logs the boot event for diagnostics.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == "android.intent.action.QUICKBOOT_POWERON"
        ) {
            Log.d("InstaBlock", "Device booted. Accessibility service will be restored by system.")
        }
    }
}
