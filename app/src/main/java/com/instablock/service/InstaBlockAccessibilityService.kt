package com.instablock.service

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

class InstaBlockAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "InstaBlockService"
        private const val PLAY_STORE_PACKAGE = "com.android.vending"
        private const val TARGET_APP_TITLE = "Instagram"
        private const val INSTAGRAM_PACKAGE_ID = "com.instagram.android"
        private val INSTALL_BUTTON_TEXTS = listOf("install", "update", "reinstall")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val eventType = event.eventType
        if (eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            eventType != AccessibilityEvent.TYPE_VIEW_CLICKED &&
            eventType != AccessibilityEvent.TYPE_VIEW_FOCUSED
        ) {
            return
        }

        // Try getting the root window, or fallback to the event source
        val rootNode = rootInActiveWindow ?: event.source ?: return

        try {
            var hasInstagram = false
            var hasInstallTrigger = false

            fun parseTree(node: AccessibilityNodeInfo?) {
                if (node == null) return
                
                val text = node.text?.toString()?.trim()?.lowercase() ?: ""
                val desc = node.contentDescription?.toString()?.trim()?.lowercase() ?: ""

                // Exact match ensures we only trigger on the actual app title node,
                // avoiding random mentions in "recommended" lists.
                if (text == "instagram" || text == "instagram lite" || desc == "instagram") {
                    hasInstagram = true
                }

                // Check for primary install/update buttons
                if (text == "install" || text == "update" || text == "reinstall" ||
                    desc == "install" || desc == "update" || desc == "reinstall") {
                    hasInstallTrigger = true
                }

                for (i in 0 until node.childCount) {
                    val child = node.getChild(i)
                    parseTree(child)
                    try {
                        child?.recycle()
                    } catch (ignore: Exception) {}
                }
            }

            parseTree(rootNode)

            if (hasInstagram && hasInstallTrigger) {
                Log.d(TAG, "Exact Instagram title and install button detected. Blocking.")
                blockAndNotify()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error processing accessibility event", e)
        } finally {
            try {
                rootNode.recycle()
            } catch (ignore: Exception) {}
        }
    }

    /**
     * Performs GLOBAL_ACTION_BACK + GLOBAL_ACTION_HOME to kick the user away
     * from the Instagram page and shows a toast message.
     */
    private fun blockAndNotify() {
        performGlobalAction(GLOBAL_ACTION_BACK)
        performGlobalAction(GLOBAL_ACTION_HOME)

        Toast.makeText(
            this,
            getString(com.instablock.R.string.toast_blocked),
            Toast.LENGTH_LONG
        ).show()

        Log.i(TAG, "Instagram installation blocked. User redirected to home screen.")
    }

    override fun onInterrupt() {
        Log.w(TAG, "InstaBlock Accessibility Service interrupted.")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "InstaBlock Accessibility Service connected and active.")
    }
}
