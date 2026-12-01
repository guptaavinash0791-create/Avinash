package com.example.managers

import com.example.android.accessibility.MikasaAccessibilityService
import com.example.android.accessibility.SwipeDirection
import com.example.android.permissions.AndroidPermissionManager

/**
 * Coordinator facade over MikasaAccessibilityService for user-authorized screen automation:
 * clicking by text/description/accessibility ID, clicking first result, forward/back/home/recents,
 * scrolling/swiping, scrolling to top/bottom, and reading visible labels.
 */
class AccessibilityAutomationService(
    private val permissionManager: AndroidPermissionManager
) {
    fun isEnabled(): Boolean = permissionManager.isAccessibilityServiceEnabled()

    fun clickByTarget(target: String): Boolean {
        return MikasaAccessibilityService.getInstance()?.performTapByText(target) == true
    }

    fun clickFirstResult(): Boolean {
        return MikasaAccessibilityService.getInstance()?.performClickFirstResult() == true
    }

    fun longPressByTarget(target: String): Boolean {
        return MikasaAccessibilityService.getInstance()?.performLongPressByText(target) == true
    }

    fun scroll(forward: Boolean): Boolean {
        return MikasaAccessibilityService.getInstance()?.performScroll(forward) == true
    }

    fun scrollToEdge(toBottom: Boolean): Boolean {
        return MikasaAccessibilityService.getInstance()?.performScrollToEdge(toBottom) == true
    }

    fun swipe(direction: SwipeDirection): Boolean {
        return MikasaAccessibilityService.getInstance()?.performSwipe(direction) == true
    }

    fun goBack(): Boolean = MikasaAccessibilityService.getInstance()?.performBackAction() == true
    fun goForward(): Boolean = MikasaAccessibilityService.getInstance()?.performForwardAction() == true
    fun goHome(): Boolean = MikasaAccessibilityService.getInstance()?.performHomeAction() == true
    fun openRecents(): Boolean = MikasaAccessibilityService.getInstance()?.performRecentsAction() == true
    fun openQuickSettings(): Boolean = MikasaAccessibilityService.getInstance()?.performQuickSettingsPanel() == true
    fun openNotificationShade(): Boolean = MikasaAccessibilityService.getInstance()?.performNotificationsPanel() == true
    fun focusTextField(label: String? = null): Boolean = MikasaAccessibilityService.getInstance()?.performFocusTextField(label) == true
    fun typeText(text: String, fieldLabel: String? = null): Boolean = MikasaAccessibilityService.getInstance()?.performTypeText(text, fieldLabel) == true
    fun selectElement(label: String): Boolean = MikasaAccessibilityService.getInstance()?.performSelectElement(label) == true
    fun readVisibleLabels(maxLabels: Int = 16): List<String> = MikasaAccessibilityService.getInstance()?.readVisibleScreenSummary(maxLabels).orEmpty()
}
