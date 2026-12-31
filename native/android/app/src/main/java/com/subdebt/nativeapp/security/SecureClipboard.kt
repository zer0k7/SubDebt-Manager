package com.subdebt.nativeapp.security

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle

object SecureClipboard {
    const val CLEAR_DELAY_MS = 30_000L

    private val handler = Handler(Looper.getMainLooper())
    private var pendingClear: Runnable? = null

    fun copySensitive(
        context: Context,
        label: String,
        secret: String,
        clearAfterMs: Long = CLEAR_DELAY_MS,
    ) {
        val appContext = context.applicationContext
        val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, secret)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras =
                PersistableBundle().apply {
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
        }
        cm.setPrimaryClip(clip)
        pendingClear?.let { handler.removeCallbacks(it) }
        val task =
            Runnable {
                clearIfMatching(appContext, secret)
            }
        pendingClear = task
        handler.postDelayed(task, clearAfterMs)
    }

    fun clearIfMatching(
        context: Context,
        secret: String,
    ) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val current =
            runCatching {
                cm.primaryClip
                    ?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)
                    ?.coerceToText(context)
                    ?.toString()
            }.getOrNull()
        if (current == secret) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching { cm.clearPrimaryClip() }
            } else {
                cm.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }
    }
}
