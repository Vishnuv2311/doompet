package dev.vishnuv.realitycheck.doomscroll.detect

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

class AccessibilityReelNode(private val info: AccessibilityNodeInfo) : ReelNode {
    override val packageName: String? get() = info.packageName?.toString()
    override val viewId: String? get() = info.viewIdResourceName
    override val text: String? get() = info.text?.toString()
    override val contentDescription: String? get() = info.contentDescription?.toString()
    override val className: String? get() = info.className?.toString()
    override val isVisibleToUser: Boolean get() = info.isVisibleToUser
    override val boundsWidth: Int get() = Rect().also(info::getBoundsInScreen).width()
    override val boundsHeight: Int get() = Rect().also(info::getBoundsInScreen).height()
    override val hasRangeInfo: Boolean get() = info.rangeInfo != null
    override val childCount: Int get() = info.childCount
    // AccessibilityNodeInfo equality is by source view and window
    override val stableId: Any get() = info

    override fun child(index: Int): ReelNode? = info.getChild(index)?.let(::AccessibilityReelNode)

    override fun findByViewId(viewId: String): List<ReelNode> =
        info.findAccessibilityNodeInfosByViewId(viewId).orEmpty().map(::AccessibilityReelNode)
}
