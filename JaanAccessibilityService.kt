package com.jaan.assistant

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class JaanAccessibilityService : AccessibilityService() {

    companion object {
        @JvmStatic
        var shouldAutoSendWhatsApp: Boolean = false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!shouldAutoSendWhatsApp || event == null) return

        val rootNode = rootInActiveWindow ?: return
        val sent = clickSendButton(rootNode)
        if (sent) {
            shouldAutoSendWhatsApp = false
        }
    }

    private fun clickSendButton(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false

        val label = node.contentDescription?.toString()?.lowercase()
            ?: node.text?.toString()?.lowercase()
            ?: ""

        if (node.isClickable && (label.contains("send") || label.contains("भेज"))) {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            return true
        }

        for (i in 0 until node.childCount) {
            if (clickSendButton(node.getChild(i))) {
                return true
            }
        }
        return false
    }

    override fun onInterrupt() {
        // Service interrupted
    }
}
