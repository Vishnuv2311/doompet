package dev.vishnuv.realitycheck.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import java.io.File

// Debug builds only: writes the active window's tree as a uiautomator-style dump, for the detector tests
// (src/test/resources/dumps, read by DumpNode). `uiautomator dump` waits for the app to go idle, which a
// playing video never does, and it disconnects this service; this reads the tree the way the detectors do.
//
//   adb shell am broadcast -a dev.vishnuv.realitycheck.DEBUG_DUMP --es name facebook_reel_1 -p dev.vishnuv.realitycheck
//   adb pull /sdcard/Android/data/dev.vishnuv.realitycheck/files/dumps/facebook_reel_1.xml
//
// --ez all true writes every window instead, as <name>_w0.xml, <name>_w1.xml and so on: a sheet can be a window of
// its own (Instagram 456's comments), and the reel app's main window is then not the active one.
// --ei reads N instead writes the trees the next N reads see, as <name>_r1.xml and on: what the detectors were given.
//
// Dumps hold captions and names from the reel app: they stay on the developer's phone until copied by hand.
internal class DebugDump(
    private val context: Context,
    private val reader: Handler,
    private val root: () -> AccessibilityNodeInfo?,
    private val allRoots: () -> List<AccessibilityNodeInfo> = { emptyList() },
) {
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            val name = intent.getStringExtra("name")?.takeIf { NAME.matches(it) } ?: "dump"
            val all = intent.getBooleanExtra("all", false)
            val reads = intent.getIntExtra("reads", 0).coerceIn(0, 20)
            reader.post {
                if (reads > 0) {
                    readName = name
                    readsLeft = reads
                    readsDone = 0
                    return@post
                }
                if (!all) return@post write(name, root())
                val roots = allRoots()
                if (roots.isEmpty()) Log.d(TAG, "dump $name: no windows")
                roots.forEachIndexed { i, r -> write("${name}_w$i", r) }
            }
        }
    }

    fun start() {
        val filter = IntentFilter(ACTION)
        // Only senders holding DUMP (adb's shell has it; ordinary apps can't get it) may ask for a dump, so no
        // other app on a debug phone can make this copy what's on screen
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, SENDER_PERMISSION, null, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter, SENDER_PERMISSION, null)
        }
    }

    private var readName = ""
    private var readsLeft = 0 // reader thread
    private var readsDone = 0

    // Reader thread: a read's tree, written while armed
    fun sawRead(root: AccessibilityNodeInfo) {
        if (readsLeft <= 0) return
        readsLeft--
        write("${readName}_r${++readsDone}", root)
    }

    fun stop() {
        try {
            context.unregisterReceiver(receiver)
        } catch (_: IllegalArgumentException) {
        }
    }

    private fun write(name: String, node: AccessibilityNodeInfo?) {
        node ?: run {
            Log.d(TAG, "dump $name: no active window")
            return
        }
        val out = StringBuilder("<?xml version='1.0' encoding='UTF-8' standalone='yes' ?><hierarchy rotation=\"0\">")
        var count = 0
        fun visit(n: AccessibilityNodeInfo, depth: Int) {
            count++
            val r = Rect().also(n::getBoundsInScreen)
            out.append("<node index=\"0\"")
                .attr("text", n.text)
                .attr("resource-id", n.viewIdResourceName)
                .attr("class", n.className)
                .attr("package", n.packageName)
                .attr("content-desc", n.contentDescription)
                .attr("selected", n.isSelected.toString())
                .attr("clickable", n.isClickable.toString())
                .attr("long-clickable", n.isLongClickable.toString())
                .attr("scrollable", n.isScrollable.toString())
                .attr("bounds", "[${r.left},${r.top}][${r.right},${r.bottom}]")
                .append(">")
            if (depth < MAX_DEPTH) for (i in 0 until n.childCount) n.getChild(i)?.let { visit(it, depth + 1) }
            out.append("</node>")
        }
        visit(node, 0)
        out.append("</hierarchy>")
        val dir = File(context.getExternalFilesDir(null), "dumps").apply { mkdirs() }
        File(dir, "$name.xml").writeText(out.toString())
        Log.d(TAG, "dump $name: $count nodes")
    }

    private fun StringBuilder.attr(key: String, value: CharSequence?): StringBuilder {
        append(' ').append(key).append("=\"")
        value?.forEach { c ->
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\n' -> append("&#10;")
                else -> if (c >= ' ') append(c)
            }
        }
        return append('"')
    }

    private companion object {
        const val TAG = "DebugDump"
        const val ACTION = "dev.vishnuv.realitycheck.DEBUG_DUMP"
        const val SENDER_PERMISSION = android.Manifest.permission.DUMP
        const val MAX_DEPTH = 80
        val NAME = Regex("[a-z0-9_]{1,60}")
    }
}
