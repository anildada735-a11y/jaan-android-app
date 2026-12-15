class JaanAccessibilityService : android.accessibilityservice.AccessibilityService() {
    companion object {
        @JvmStatic
        var shouldAutoSendWhatsApp: Boolean = false
    }

    override fun onAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent?) {
        shouldAutoSendWhatsApp = false
    }

    override fun onInterrupt() {}
}
