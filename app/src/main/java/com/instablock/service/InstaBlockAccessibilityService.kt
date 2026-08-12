package com.instablock.service

import android.accessibilityservice.AccessibilityService
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.instablock.receiver.InstaBlockDeviceAdminReceiver

/**
 * Accessibility service with two jobs:
 *
 * 1. BLOCK INSTAGRAM — If the foreground app is Instagram, send the user home.
 *    Detection: event.packageName check only. No text scanning.
 *
 * 2. PREVENT SELF-UNINSTALL — Block device admin deactivation and the InstaBlock
 *    app-info/uninstall page in Settings. This makes InstaBlock un-removable
 *    from the phone itself. ADB from a PC still works.
 *    Detection: className check + targeted text scan ONLY inside Settings.
 */
class InstaBlockAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "InstaBlockService"

        // Instagram packages to block
        private val BLOCKED_PACKAGES = setOf(
            "com.instagram.android",
            "com.instagram.lite"
        )

        // Settings app packages (stock Android + Samsung variants)
        private val SETTINGS_PACKAGES = setOf(
            "com.android.settings",
            "com.samsung.android.settings",
            "com.samsung.android.sm",
            "com.samsung.android.lool",
            "com.samsung.android.appmanager"
        )

        // Our own package — to avoid blocking ourselves
        private const val SELF_PACKAGE = "com.instablock"

        private const val COOLDOWN_MS = 2000L
        private const val SETTINGS_COOLDOWN_MS = 1500L
    }

    private var lastInstagramBlockTime = 0L
    private var lastSettingsBlockTime = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val packageName = event.packageName?.toString() ?: return

        // Never interfere with ourselves
        if (packageName == SELF_PACKAGE) return

        // ── LAYER 1: Block Instagram ──────────────────────────────────────
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (packageName in BLOCKED_PACKAGES) {
                val now = System.currentTimeMillis()
                if (now - lastInstagramBlockTime >= COOLDOWN_MS) {
                    lastInstagramBlockTime = now
                    Log.d(TAG, "Instagram detected (package: $packageName). Closing.")
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    Toast.makeText(this, getString(com.instablock.R.string.toast_blocked), Toast.LENGTH_SHORT).show()
                }
                return
            }
        }

        // ── LAYER 2: Block Device Admin deactivation screen (only for InstaBlock) ─
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val className = event.className?.toString() ?: ""
            if (className.contains("DeviceAdmin", ignoreCase = true) && isOurAdminActive()) {
                // Check if this screen is actually about InstaBlock, not another app
                val rootNode = rootInActiveWindow
                if (rootNode != null) {
                    try {
                        if (treeContainsOurApp(rootNode)) {
                            val now = System.currentTimeMillis()
                            if (now - lastSettingsBlockTime >= SETTINGS_COOLDOWN_MS) {
                                lastSettingsBlockTime = now
                                Log.d(TAG, "InstaBlock device admin deactivation detected. Blocking.")
                                performGlobalAction(GLOBAL_ACTION_BACK)
                                performGlobalAction(GLOBAL_ACTION_HOME)
                                Toast.makeText(this, "InstaBlock cannot be deactivated from this device.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error scanning DeviceAdmin screen", e)
                    } finally {
                        try { rootNode.recycle() } catch (_: Exception) {}
                    }
                }
                return
            }
        }

        // ── LAYER 3: Block InstaBlock app-info/uninstall in Settings ──────
        if (packageName in SETTINGS_PACKAGES) {
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            ) {
                val now = System.currentTimeMillis()
                if (now - lastSettingsBlockTime < SETTINGS_COOLDOWN_MS) return

                val rootNode = rootInActiveWindow ?: return
                try {
                    if (isInstaBlockUninstallPage(rootNode)) {
                        lastSettingsBlockTime = now
                        Log.d(TAG, "InstaBlock uninstall page detected in Settings. Blocking.")
                        performGlobalAction(GLOBAL_ACTION_BACK)
                        performGlobalAction(GLOBAL_ACTION_HOME)
                        Toast.makeText(this, "InstaBlock cannot be removed from this device.", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error scanning Settings", e)
                } finally {
                    try { rootNode.recycle() } catch (_: Exception) {}
                }
            }
        }
    }

    /**
     * Checks if the current Settings screen is showing InstaBlock's app details
     * or uninstall page. Only called when inside the Settings app.
     *
     * Looks for "InstaBlock" (our app name) appearing on the same screen as
     * "Uninstall" or "Disable" or "Deactivate".
     */
    private fun isInstaBlockUninstallPage(root: AccessibilityNodeInfo): Boolean {
        var foundInstaBlock = false
        var foundUninstallAction = false

        fun scan(node: AccessibilityNodeInfo?) {
            if (node == null) return
            if (foundInstaBlock && foundUninstallAction) return // early exit

            val text = node.text?.toString()?.trim() ?: ""
            val desc = node.contentDescription?.toString()?.trim() ?: ""
            val combined = "$text $desc".lowercase()

            // Look for our app name
            if (combined.contains("instablock") || combined.contains("com.instablock")) {
                foundInstaBlock = true
            }

            // Look for uninstall/deactivate actions
            if (combined.contains("uninstall") || combined.contains("deactivate") || combined.contains("disable")) {
                foundUninstallAction = true
            }

            for (i in 0 until node.childCount) {
                if (foundInstaBlock && foundUninstallAction) return
                val child = node.getChild(i)
                scan(child)
                try { child?.recycle() } catch (_: Exception) {}
            }
        }

        scan(root)
        return foundInstaBlock && foundUninstallAction
    }

    /**
     * Quick scan to check if a screen mentions InstaBlock (our app).
     * Used by Layer 2 to only block device admin deactivation for OUR app,
     * not for other device admin apps.
     */
    private fun treeContainsOurApp(root: AccessibilityNodeInfo): Boolean {
        var found = false

        fun scan(node: AccessibilityNodeInfo?) {
            if (node == null || found) return

            val text = node.text?.toString()?.trim() ?: ""
            val desc = node.contentDescription?.toString()?.trim() ?: ""
            val combined = "$text $desc".lowercase()

            if (combined.contains("instablock") || combined.contains("com.instablock")) {
                found = true
                return
            }

            for (i in 0 until node.childCount) {
                if (found) return
                val child = node.getChild(i)
                scan(child)
                try { child?.recycle() } catch (_: Exception) {}
            }
        }

        scan(root)
        return found
    }

    /**
     * Checks if our Device Admin is currently active.
     * If it IS active and someone opens the deactivation screen, we block it.
     * If it's NOT active (e.g. during initial setup), we allow activation to proceed.
     */
    private fun isOurAdminActive(): Boolean {
        return try {
            val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val adminComponent = ComponentName(this, InstaBlockDeviceAdminReceiver::class.java)
            dpm.isAdminActive(adminComponent)
        } catch (e: Exception) {
            false
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "InstaBlock Accessibility Service interrupted.")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "InstaBlock Accessibility Service connected and active.")
    }
}
