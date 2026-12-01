package com.example.android.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SwipeDirection {
    UP,
    DOWN,
    LEFT,
    RIGHT
}

/**
 * User-authorized AccessibilityService for Mikasa AI.
 * Strictly operates ONLY on explicit user commands:
 * - Read visible UI nodes & accessibility labels/contentDescriptions
 * - Tap / Click UI element
 * - Long press UI element (ACTION_LONG_CLICK or GestureDescription >= 650ms)
 * - Scroll (forward/backward)
 * - Swipe (UP, DOWN, LEFT, RIGHT)
 * - Global actions: Back, Home, Recents
 * - Focus text field, Enter text (non-password), Select UI element
 * Never logs keystrokes, never reads password fields, and never runs hidden surveillance.
 */
class MikasaAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        _instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally passive: only inspect active window when user explicitly invokes a command.
    }

    override fun onInterrupt() {
        _isConnected.value = false
    }

    override fun onDestroy() {
        super.onDestroy()
        _instance = null
        _isConnected.value = false
    }

    fun performBackAction(): Boolean {
        return performGlobalAction(GLOBAL_ACTION_BACK)
    }

    fun performHomeAction(): Boolean {
        return performGlobalAction(GLOBAL_ACTION_HOME)
    }

    fun performRecentsAction(): Boolean {
        return performGlobalAction(GLOBAL_ACTION_RECENTS)
    }

    fun performQuickSettingsPanel(): Boolean {
        return performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
    }

    fun performNotificationsPanel(): Boolean {
        return performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    }

    fun performForwardAction(): Boolean {
        val root = rootInActiveWindow ?: return false
        val forwardLabels = listOf("forward", "next", "continue", "ahead", "aage")
        val target = forwardLabels.firstNotNullOfOrNull { label ->
            findNodeByText(root, label)
        } ?: return false
        return clickNodeOrCenter(target)
    }

    fun performScroll(forward: Boolean = true): Boolean {
        val root = rootInActiveWindow ?: return false
        val scrollableNode = findFirstScrollable(root) ?: return false
        val action = if (forward) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        return scrollableNode.performAction(action)
    }

    fun performScrollToEdge(toBottom: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val scrollableNode = findFirstScrollable(root) ?: return false
        val action = if (toBottom) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        var scrolledAny = false
        for (step in 0 until 8) {
            if (!scrollableNode.performAction(action)) break
            scrolledAny = true
        }
        return scrolledAny
    }

    fun performSwipe(direction: SwipeDirection): Boolean {
        val dm = resources.displayMetrics
        val width = dm.widthPixels.toFloat().coerceAtLeast(400f)
        val height = dm.heightPixels.toFloat().coerceAtLeast(800f)
        val cx = width * 0.5f
        val cy = height * 0.5f

        val path = Path().apply {
            when (direction) {
                SwipeDirection.UP -> {
                    moveTo(cx, height * 0.72f)
                    lineTo(cx, height * 0.28f)
                }
                SwipeDirection.DOWN -> {
                    moveTo(cx, height * 0.28f)
                    lineTo(cx, height * 0.72f)
                }
                SwipeDirection.LEFT -> {
                    moveTo(width * 0.80f, cy)
                    lineTo(width * 0.20f, cy)
                }
                SwipeDirection.RIGHT -> {
                    moveTo(width * 0.20f, cy)
                    lineTo(width * 0.80f, cy)
                }
            }
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 260L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun performTapByText(targetLabel: String): Boolean {
        val query = targetLabel.trim()
        if (query.isEmpty()) return false
        if (query.equals("first result", ignoreCase = true) ||
            query.equals("the first result", ignoreCase = true) ||
            query.equals("first item", ignoreCase = true)
        ) {
            return performClickFirstResult()
        }
        val root = rootInActiveWindow ?: return false
        val matched = findNodeByText(root, query) ?: return false
        return clickNodeOrCenter(matched)
    }

    fun performClickFirstResult(): Boolean {
        val root = rootInActiveWindow ?: return false
        val scrollable = findFirstScrollable(root)
        val searchRoot = scrollable ?: root
        val candidate = findFirstMeaningfulClickable(searchRoot) ?: return false
        return clickNodeOrCenter(candidate)
    }

    private fun clickNodeOrCenter(matched: AccessibilityNodeInfo): Boolean {
        var clickable: AccessibilityNodeInfo? = matched
        while (clickable != null && !clickable.isClickable) {
            clickable = clickable.parent
        }
        if (clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) {
            return true
        }
        // Fallback: dispatch tap gesture at node center if bounds are valid
        val rect = Rect()
        matched.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            val path = Path().apply { moveTo(rect.exactCenterX(), rect.exactCenterY()) }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
            return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
        }
        return false
    }

    fun performLongPressByText(targetLabel: String): Boolean {
        val query = targetLabel.trim()
        val root = rootInActiveWindow ?: return false
        if (query.isEmpty()) {
            val dm = resources.displayMetrics
            val cx = (dm.widthPixels.toFloat().coerceAtLeast(400f)) * 0.5f
            val cy = (dm.heightPixels.toFloat().coerceAtLeast(800f)) * 0.5f
            val path = Path().apply { moveTo(cx, cy) }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 700L)
            return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
        }

        val matched = findNodeByText(root, query) ?: return false
        var longClickable: AccessibilityNodeInfo? = matched
        while (longClickable != null && !longClickable.isLongClickable) {
            longClickable = longClickable.parent
        }
        if (longClickable?.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK) == true) {
            return true
        }

        val rect = Rect()
        matched.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            val path = Path().apply { moveTo(rect.exactCenterX(), rect.exactCenterY()) }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 700L)
            return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
        }
        return false
    }

    fun performFocusTextField(targetLabel: String? = null): Boolean {
        val root = rootInActiveWindow ?: return false
        val targetNode = if (!targetLabel.isNullOrBlank()) {
            findEditableByHintOrText(root, targetLabel.trim()) ?: findFirstEditable(root)
        } else {
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findFirstEditable(root)
        } ?: return false

        if (targetNode.isPassword) return false
        return targetNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS) ||
            targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    fun performSelectElement(targetLabel: String): Boolean {
        val query = targetLabel.trim()
        if (query.isEmpty()) return false
        val root = rootInActiveWindow ?: return false
        val matched = findNodeByText(root, query) ?: return false
        if (matched.performAction(AccessibilityNodeInfo.ACTION_SELECT)) {
            return true
        }
        if (matched.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)) {
            return matched.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
        return performTapByText(query)
    }

    fun performTypeText(text: String, targetFieldLabel: String? = null): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = if (!targetFieldLabel.isNullOrBlank()) {
            findEditableByHintOrText(root, targetFieldLabel.trim()) ?: findFirstEditable(root)
        } else {
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findFirstEditable(root)
        } ?: return false

        if (focused.isPassword) return false
        focused.performAction(AccessibilityNodeInfo.ACTION_FOCUS)

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun readVisibleScreenSummary(maxLabels: Int = 14): List<String> {
        val root = rootInActiveWindow ?: return emptyList()
        val labels = mutableListOf<String>()
        collectSafeLabels(root, labels, maxLabels)
        return labels.distinct()
    }

    private fun collectSafeLabels(
        node: AccessibilityNodeInfo?,
        output: MutableList<String>,
        maxLabels: Int
    ) {
        if (node == null || output.size >= maxLabels) return
        if (!node.isPassword) {
            val label = node.text?.toString()?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            if (label != null && label.length <= 80) {
                output.add(label)
            }
        }
        for (i in 0 until node.childCount) {
            if (output.size >= maxLabels) break
            collectSafeLabels(node.getChild(i), output, maxLabels)
        }
    }

    private fun findFirstScrollable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val found = findFirstScrollable(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun findFirstMeaningfulClickable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null || node.isPassword) return null
        if (node.isClickable && !node.isEditable) {
            val hasLabel = !node.text.isNullOrBlank() ||
                !node.contentDescription.isNullOrBlank() ||
                node.childCount > 0
            if (hasLabel) return node
        }
        for (i in 0 until node.childCount) {
            val found = findFirstMeaningfulClickable(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun findNodeByText(
        node: AccessibilityNodeInfo?,
        query: String
    ): AccessibilityNodeInfo? {
        if (node == null || node.isPassword) return null
        val text = node.text?.toString().orEmpty()
        val desc = node.contentDescription?.toString().orEmpty()
        val hint = node.hintText?.toString().orEmpty()
        val viewId = node.viewIdResourceName.orEmpty().substringAfterLast('/')
        if (text.contains(query, ignoreCase = true) ||
            desc.contains(query, ignoreCase = true) ||
            hint.contains(query, ignoreCase = true) ||
            (viewId.isNotBlank() && viewId.contains(query, ignoreCase = true))
        ) {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findNodeByText(node.getChild(i), query)
            if (found != null) return found
        }
        return null
    }

    private fun findEditableByHintOrText(
        node: AccessibilityNodeInfo?,
        query: String
    ): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && !node.isPassword) {
            val text = node.text?.toString().orEmpty()
            val desc = node.contentDescription?.toString().orEmpty()
            val hint = node.hintText?.toString().orEmpty()
            if (text.contains(query, ignoreCase = true) ||
                desc.contains(query, ignoreCase = true) ||
                hint.contains(query, ignoreCase = true)
            ) {
                return node
            }
        }
        for (i in 0 until node.childCount) {
            val found = findEditableByHintOrText(node.getChild(i), query)
            if (found != null) return found
        }
        return null
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && !node.isPassword) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditable(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    companion object {
        @Volatile
        private var _instance: MikasaAccessibilityService? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun getInstance(): MikasaAccessibilityService? = _instance
    }
}
