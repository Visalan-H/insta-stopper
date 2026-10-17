package dev.visalan.instastopper.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class InstagramAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Detection arrives in a later ticket.
    }

    override fun onInterrupt() = Unit
}
