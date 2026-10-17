package dev.visalan.instastopper.setup

import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import dev.visalan.instastopper.service.InstagramAccessibilityService

/** What the app can tell about a setup step. */
enum class StepState { Done, NotDone, CheckManually }

/** True when [enabledServices] (the colon-separated setting value) lists [component]. */
fun isServiceListed(enabledServices: String?, packageName: String, className: String): Boolean {
    if (enabledServices.isNullOrBlank()) return false
    return enabledServices.split(':').any { entry ->
        val parts = entry.trim().split('/')
        if (parts.size != 2 || parts[0] != packageName) return@any false
        val cls = if (parts[1].startsWith(".")) packageName + parts[1] else parts[1]
        cls == className
    }
}

fun toStepState(done: Boolean): StepState = if (done) StepState.Done else StepState.NotDone

fun isAccessibilityEnabled(context: Context): Boolean {
    val raw = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    )
    return isServiceListed(raw, context.packageName, InstagramAccessibilityService::class.java.name)
}

fun isBatteryUnrestricted(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}
