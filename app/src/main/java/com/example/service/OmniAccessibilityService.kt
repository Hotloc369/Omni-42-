package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * User-opt-in AccessibilityService empowering Omni to:
 * 1. Read the current app package & interactive UI hierarchy (for both Cloud & Local GGUF models).
 * 2. Tap UI buttons/elements by label or exact (x, y) coordinates.
 * 3. Type/paste text into active or named input fields inside other apps.
 * 4. Scroll screens and perform global system navigation (Back, Home, Recents, Notifications).
 */
class OmniAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "OmniAccessibility"

        @Volatile
        private var currentService: OmniAccessibilityService? = null

        private val _isEnabled = MutableStateFlow(false)
        val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

        @Volatile
        private var lastForegroundPackage: String = ""

        fun getInstance(): OmniAccessibilityService? = currentService

        fun isServiceActive(context: Context): Boolean {
            if (currentService != null) return true
            val enabled = try {
                val setting = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ).orEmpty()
                setting.contains(context.packageName, ignoreCase = true)
            } catch (_: Exception) {
                false
            }
            _isEnabled.value = enabled
            return enabled
        }

        fun readLiveScreenText(maxNodes: Int = 55): String {
            return currentService?.readScreenSnapshot(maxNodes).orEmpty()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        currentService = this
        _isEnabled.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString().orEmpty()
        if (pkg.isNotBlank() && pkg != packageName) {
            lastForegroundPackage = pkg
        }
    }

    override fun onInterrupt() {
    }

    override fun onDestroy() {
        currentService = null
        _isEnabled.value = false
        super.onDestroy()
    }

    fun previewBehind(): String {
        if (getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked != false) return ""
        return runCatching {
            val root = windows.asSequence().filter {
                it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION
            }.mapNotNull { it.root }.firstOrNull {
                it.packageName != null && it.packageName.toString() != packageName
            } ?: return ""
            val parts = linkedSetOf<String>()
            var visited = 0
            fun collect(node: AccessibilityNodeInfo?, depth: Int) {
                if (node == null || depth > 20 || ++visited > 300 || node.isPassword || node.isEditable) return
                if (node.isVisibleToUser) {
                    val label = (node.text ?: node.contentDescription)?.toString()?.trim().orEmpty()
                    if (label.isNotBlank()) parts.add(label.take(600))
                }
                for (i in 0 until node.childCount) {
                    if (visited >= 300) break
                    collect(node.getChild(i), depth + 1)
                }
            }
            collect(root, 0)
            parts.joinToString("\n").take(4000)
        }.getOrDefault("")
    }

    fun readScreenSnapshot(maxNodes: Int = 55): String {
        val root = try {
            rootInActiveWindow
        } catch (_: Exception) {
            null
        } ?: return ""

        val pkg = root.packageName?.toString()?.ifBlank { lastForegroundPackage } ?: lastForegroundPackage
        val items = mutableListOf<String>()
        val editableHints = mutableListOf<String>()
        val seen = HashSet<String>()
        val rect = Rect()

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || node.isPassword || items.size >= maxNodes || depth > 18) return
            val label = sequenceOf(
                node.text?.toString(),
                node.contentDescription?.toString(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString() else null
            ).firstOrNull { !it.isNullOrBlank() }?.trim()

            if (node.isEditable) {
                node.getBoundsInScreen(rect)
                val hint = label ?: "поле ввода"
                editableHints.add("$hint [${rect.centerX()},${rect.centerY()}]")
            }

            if (!label.isNullOrBlank()) {
                node.getBoundsInScreen(rect)
                val roleTag = when {
                    node.isEditable -> "Поле"
                    node.isClickable -> "Кнопка"
                    else -> "Текст"
                }
                val entry = "$roleTag: «${label.take(60)}» (${rect.centerX()},${rect.centerY()})"
                if (seen.add(entry)) {
                    items.add(entry)
                }
            }

            for (i in 0 until node.childCount) {
                traverse(node.getChild(i), depth + 1)
                if (items.size >= maxNodes) break
            }
        }

        traverse(root, 0)

        return buildString {
            append("[АКТИВНОЕ ОКНО ТЕЛЕФОНА: приложение=$pkg]\n")
            if (editableHints.isNotEmpty()) {
                append("Поля ввода: ").append(editableHints.take(5).joinToString(", ")).append('\n')
            }
            if (items.isNotEmpty()) {
                append("Элементы на экране:\n")
                items.forEach { append("- ").append(it).append('\n') }
            }
        }.trim()
    }

    fun tapByText(targetText: String): Boolean {
        val root = try {
            rootInActiveWindow
        } catch (_: Exception) {
            null
        } ?: return false
        val q = targetText.trim().lowercase()
        if (q.isBlank()) return false

        var exactMatch: AccessibilityNodeInfo? = null
        var partialMatch: AccessibilityNodeInfo? = null

        fun findNode(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 20 || exactMatch != null) return
            val label = sequenceOf(
                node.text?.toString(),
                node.contentDescription?.toString(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString() else null
            ).firstOrNull { !it.isNullOrBlank() }?.trim()?.lowercase()

            if (!label.isNullOrBlank()) {
                if (label == q) {
                    exactMatch = node
                    return
                } else if (partialMatch == null && (label.contains(q) || q.contains(label))) {
                    partialMatch = node
                }
            }

            for (i in 0 until node.childCount) {
                findNode(node.getChild(i), depth + 1)
                if (exactMatch != null) return
            }
        }

        findNode(root, 0)
        val match = exactMatch ?: partialMatch ?: return false

        // Climb to clickable ancestor if needed
        var clickable: AccessibilityNodeInfo? = match
        while (clickable != null && !clickable.isClickable) {
            clickable = clickable.parent
        }
        if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }

        // Fallback: dispatch tap gesture at center coordinates
        val rect = Rect()
        match.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            return tapAt(rect.centerX().toFloat(), rect.centerY().toFloat())
        }
        return false
    }

    fun tapAt(x: Float, y: Float): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        return try {
            val path = Path().apply { moveTo(x, y) }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            dispatchGesture(gesture, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "tapAt failed", e)
            false
        }
    }

    fun typeTextInApp(text: String, fieldHint: String? = null): Boolean {
        val root = try {
            rootInActiveWindow
        } catch (_: Exception) {
            null
        } ?: return false

        val cleanHint = fieldHint?.trim()?.lowercase().orEmpty()
        var focusedEditable: AccessibilityNodeInfo? = null
        var hintedEditable: AccessibilityNodeInfo? = null
        var firstEditable: AccessibilityNodeInfo? = null

        fun scan(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 20) return
            if (!node.isPassword && node.isEditable && node.isEnabled) {
                if (firstEditable == null) firstEditable = node
                if (node.isFocused) focusedEditable = node
                if (cleanHint.isNotBlank()) {
                    val desc = sequenceOf(
                        node.text?.toString(),
                        node.contentDescription?.toString(),
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString() else null
                    ).firstOrNull { !it.isNullOrBlank() }?.lowercase().orEmpty()
                    if (desc.contains(cleanHint)) {
                        hintedEditable = node
                    }
                }
            }
            for (i in 0 until node.childCount) {
                scan(node.getChild(i), depth + 1)
            }
        }

        scan(root, 0)

        val target = (if (cleanHint.isNotBlank()) hintedEditable else null)
            ?: focusedEditable
            ?: firstEditable
            ?: return false

        // Focus / tap target field
        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        target.performAction(AccessibilityNodeInfo.ACTION_CLICK)

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        if (target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            return true
        }

        // Clipboard paste fallback for apps/WebViews that ignore ACTION_SET_TEXT
        return try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("OmniInput", text))
            target.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        } catch (e: Exception) {
            Log.w(TAG, "Clipboard paste fallback failed", e)
            false
        }
    }

    fun scrollScreen(scrollDown: Boolean): Boolean {
        val root = try {
            rootInActiveWindow
        } catch (_: Exception) {
            null
        }
        if (root != null) {
            var scrollableNode: AccessibilityNodeInfo? = null
            fun findScrollable(node: AccessibilityNodeInfo?, depth: Int) {
                if (node == null || depth > 16 || scrollableNode != null) return
                if (node.isScrollable) {
                    scrollableNode = node
                    return
                }
                for (i in 0 until node.childCount) {
                    findScrollable(node.getChild(i), depth + 1)
                }
            }
            findScrollable(root, 0)
            val action = if (scrollDown) {
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            } else {
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            if (scrollableNode?.performAction(action) == true) {
                return true
            }
        }

        // Gesture swipe fallback
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val dm = resources.displayMetrics
            val cx = dm.widthPixels / 2f
            val startY = if (scrollDown) dm.heightPixels * 0.72f else dm.heightPixels * 0.30f
            val endY = if (scrollDown) dm.heightPixels * 0.28f else dm.heightPixels * 0.75f
            val path = Path().apply {
                moveTo(cx, startY)
                lineTo(cx, endY)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 260L)
            return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
        }
        return false
    }

    fun performGlobalNav(command: String): Boolean {
        val actionId = when (command.trim().uppercase()) {
            "BACK", "НАЗАД" -> GLOBAL_ACTION_BACK
            "HOME", "ДОМОЙ" -> GLOBAL_ACTION_HOME
            "RECENTS", "НЕДАВНИЕ" -> GLOBAL_ACTION_RECENTS
            "NOTIFICATIONS", "ШТОРКА", "УВЕДОМЛЕНИЯ" -> GLOBAL_ACTION_NOTIFICATIONS
            "QUICK_SETTINGS", "БЫСТРЫЕ_НАСТРОЙКИ" -> GLOBAL_ACTION_QUICK_SETTINGS
            else -> return false
        }
        return performGlobalAction(actionId)
    }
}
