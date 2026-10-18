package dev.visalan.instastopper.setup

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast

private fun appInfoIntent(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

private fun start(context: Context, intent: Intent): Boolean = try {
    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

/** Tries each intent in order, then App info, then the main settings page. */
private fun startFirst(context: Context, vararg intents: Intent) {
    for (intent in intents) if (start(context, intent)) return
    if (start(context, appInfoIntent(context))) return
    if (start(context, Intent(Settings.ACTION_SETTINGS))) return
    Toast.makeText(context, "Could not open settings. Open Settings by hand.", Toast.LENGTH_LONG).show()
}

fun openAccessibilitySettings(context: Context) =
    startFirst(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

fun openAppInfo(context: Context) = startFirst(context)

fun openAutostart(context: Context) {
    val securityCenter = Intent().setComponent(
        ComponentName(
            "com.miui.securitycenter",
            "com.miui.permcenter.autostart.AutoStartManagementActivity",
        ),
    )
    startFirst(context, securityCenter)
}

fun openBatterySettings(context: Context) {
    startFirst(
        context,
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
    )
}

fun openBackgroundPopups(context: Context) {
    val permissionEditor = Intent("miui.intent.action.APP_PERM_EDITOR")
        .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
        .putExtra("extra_pkgname", context.packageName)
    startFirst(context, permissionEditor)
}
