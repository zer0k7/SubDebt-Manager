package com.subdebt.nativeapp.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import java.util.WeakHashMap

object SecureWindowRefCounter {
    private val lock = Any()
    private val counts = WeakHashMap<Window, Int>()

    fun acquire(window: Window) {
        val shouldAdd =
            synchronized(lock) {
                val next = (counts[window] ?: 0) + 1
                counts[window] = next
                next == 1
            }
        if (shouldAdd) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    fun release(window: Window) {
        val shouldClear =
            synchronized(lock) {
                val current = counts[window] ?: return@synchronized false
                if (current <= 1) {
                    counts.remove(window)
                    true
                } else {
                    counts[window] = current - 1
                    false
                }
            }
        if (shouldClear) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

@Composable
fun SecureWindowEffect(enabled: Boolean) {
    val context = LocalContext.current
    DisposableEffect(enabled, context) {
        val window = if (enabled) context.findActivity()?.window else null
        if (window != null) {
            SecureWindowRefCounter.acquire(window)
        }
        onDispose {
            if (window != null) {
                SecureWindowRefCounter.release(window)
            }
        }
    }
}
