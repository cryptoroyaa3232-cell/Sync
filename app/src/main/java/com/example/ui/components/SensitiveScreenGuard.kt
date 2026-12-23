package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import java.util.WeakHashMap

/**
 * Reference-counted FLAG_SECURE guard so overlapping sensitive composables/dialogs
 * never clear screenshot and Recents protection while another sensitive surface is active.
 */
private object SecureWindowRegistry {
    private val counts = WeakHashMap<Activity, Int>()

    @Synchronized
    fun acquire(activity: Activity) {
        val next = (counts[activity] ?: 0) + 1
        counts[activity] = next
        if (next == 1) {
            activity.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    @Synchronized
    fun release(activity: Activity) {
        val current = counts[activity] ?: return
        if (current <= 1) {
            counts.remove(activity)
            activity.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            counts[activity] = current - 1
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun SensitiveScreenGuard() {
    val context = LocalContext.current
    DisposableEffect(context) {
        val activity = context.findActivity()
        if (activity != null) {
            SecureWindowRegistry.acquire(activity)
        }
        onDispose {
            if (activity != null) {
                SecureWindowRegistry.release(activity)
            }
        }
    }
}
