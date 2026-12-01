package com.example.managers

import com.example.android.accessibility.MikasaAccessibilityService
import com.example.android.accessibility.SwipeDirection
import com.example.android.permissions.AndroidPermissionManager

/**
 * Single-responsibility manager delegating explicit user-requested Accessibility actions
 * (Tap, Long Press, Swipe, Scroll, Back, Home, Recents, Focus, Type, Select).
 */
class AccessibilityManager(
    private val permissionManager: AndroidPermissionManager
) {
    fun isEnabled(): Boolean = permissionManager.isAccessibilityServiceEnabled()

    fun tap(label: String): Boolean = MikasaAccessibilityService.getInstance()?.performTapByText(label) == true
    fun longPress(label: String): Boolean = MikasaAccessibilityService.getInstance()?.performLongPressByText(label) == true
    fun swipe(direction: SwipeDirection): Boolean = MikasaAccessibilityService.getInstance()?.performSwipe(direction) == true
    fun scroll(forward: Boolean): Boolean = MikasaAccessibilityService.getInstance()?.performScroll(forward) == true
    fun back(): Boolean = MikasaAccessibilityService.getInstance()?.performBackAction() == true
    fun home(): Boolean = MikasaAccessibilityService.getInstance()?.performHomeAction() == true
    fun recents(): Boolean = MikasaAccessibilityService.getInstance()?.performRecentsAction() == true
    fun focus(label: String? = null): Boolean = MikasaAccessibilityService.getInstance()?.performFocusTextField(label) == true
    fun type(text: String, fieldLabel: String? = null): Boolean = MikasaAccessibilityService.getInstance()?.performTypeText(text, fieldLabel) == true
    fun select(label: String): Boolean = MikasaAccessibilityService.getInstance()?.performSelectElement(label) == true
    fun readScreen(): List<String> = MikasaAccessibilityService.getInstance()?.readVisibleScreenSummary().orEmpty()
}
