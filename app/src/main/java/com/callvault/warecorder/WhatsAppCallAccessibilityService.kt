package com.callvault.warecorder

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class WhatsAppCallAccessibilityService : AccessibilityService() {

    private val timerRegex = Regex("^\\d{1,2}:\\d{2}(:\\d{2})?$")

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkgName = event?.packageName?.toString() ?: return
        val isWhatsApp = pkgName == "com.whatsapp" ||
            (pkgName == "com.whatsapp.w4b" && RecorderPrefs.isIncludeWaBusiness(this))

        if (!isWhatsApp) return

        val root = rootInActiveWindow ?: return
        val texts = mutableListOf<String>()
        collectNodeTexts(root, texts)
        if (texts.isEmpty()) return

        val joinedLower = texts.joinToString(" | ").lowercase()
        val hasTimer = texts.any { timerRegex.matches(it.trim()) }
        val isIncomingScreen = joinedLower.contains("incoming voice call") ||
            joinedLower.contains("incoming video call") ||
            (joinedLower.contains("answer") && joinedLower.contains("decline"))
        val isOutgoingScreen = joinedLower.contains("calling") ||
            joinedLower.contains("ringing") ||
            joinedLower.contains("requesting")
        val isActiveCallControls = (joinedLower.contains("end-to-end encrypted") ||
            joinedLower.contains("whatsapp voice call") ||
            joinedLower.contains("whatsapp video call")) &&
            (hasTimer || isOutgoingScreen || joinedLower.contains("mute") || joinedLower.contains("speaker"))

        if (isIncomingScreen) {
            CallSessionManager.onCallSignal(
                context = this,
                source = "accessibility",
                active = true,
                direction = "Incoming",
                contactName = extractContactName(texts)
            )
        } else if (isActiveCallControls || isOutgoingScreen) {
            val direction = if (CallSessionManager.currentCallDirection == "Incoming" && hasTimer) {
                "Incoming"
            } else if (isOutgoingScreen) {
                "Outgoing"
            } else {
                CallSessionManager.currentCallDirection
            }
            CallSessionManager.onCallSignal(
                context = this,
                source = "accessibility",
                active = true,
                direction = direction,
                contactName = extractContactName(texts)
            )
        } else if (CallSessionManager.isAccessibilityCallActive) {
            CallSessionManager.onCallSignal(
                context = this,
                source = "accessibility",
                active = false
            )
        }
    }

    private fun collectNodeTexts(node: AccessibilityNodeInfo?, out: MutableList<String>) {
        if (node == null) return
        node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
        node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
        for (i in 0 until node.childCount) {
            collectNodeTexts(node.getChild(i), out)
        }
    }

    private fun extractContactName(texts: List<String>): String {
        val ignored = setOf(
            "end-to-end encrypted",
            "whatsapp voice call",
            "whatsapp video call",
            "incoming voice call",
            "incoming video call",
            "calling",
            "ringing",
            "mute",
            "speaker",
            "answer",
            "decline",
            "hang up",
            "end call",
            "video",
            "add participant"
        )
        return texts.firstOrNull { candidate ->
            val lower = candidate.lowercase()
            candidate.length in 2..40 &&
                !timerRegex.matches(candidate) &&
                ignored.none { lower.contains(it) }
        } ?: "WhatsApp_Contact"
    }

    override fun onInterrupt() {
        CallSessionManager.onCallSignal(this, source = "accessibility", active = false)
    }
}
