package dev.visalan.instastopper.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import dev.visalan.instastopper.BuildConfig
import dev.visalan.instastopper.snapshot.NodeInfoAdapter
import dev.visalan.instastopper.snapshot.scrubbed
import java.io.File

class InstagramAccessibilityService : AccessibilityService() {

    private val dumpReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            dumpCurrentScreen()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (BuildConfig.DEBUG) {
            val filter = IntentFilter(ACTION_DUMP)
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(dumpReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(dumpReceiver, filter)
            }
            Log.i(TAG, "Debug dump ready. Send broadcast $ACTION_DUMP")
        }
    }

    override fun onDestroy() {
        if (BuildConfig.DEBUG) {
            try {
                unregisterReceiver(dumpReceiver)
            } catch (_: IllegalArgumentException) {
            }
        }
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Detection arrives in a later ticket.
    }

    override fun onInterrupt() = Unit

    @Suppress("DEPRECATION") // recycle() still matters on API 26 to 32
    private fun dumpCurrentScreen() {
        val root = rootInActiveWindow
        if (root == null) {
            Log.w(TAG, "Dump skipped: no active window")
            return
        }
        try {
            val json = NodeInfoAdapter.toSnapshot(root).scrubbed().toJson()
            val dir = getExternalFilesDir(null) ?: filesDir
            val file = File(dir, "snapshot-${System.currentTimeMillis()}.json")
            file.writeText(json)
            Log.i(TAG, "Snapshot written to ${file.absolutePath}")
        } finally {
            root.recycle()
        }
    }

    companion object {
        const val ACTION_DUMP = "dev.visalan.instastopper.DUMP"
        private const val TAG = "InstaStopper"
    }
}
