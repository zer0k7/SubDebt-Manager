package com.subdebt.nativeapp.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class LockSessionState(
    val isLockEnabled: Boolean = false,
    val isLocked: Boolean = false,
    val sessionGeneration: Long = 1L,
    val failedAttempts: Int = 0,
    val cooldownUntilElapsedMs: Long = 0L,
    val lastBackgroundElapsedMs: Long? = null,
    val timeoutSeconds: Int = 0,
    val errorMessage: String? = null,
)

class AppLockManager(
    private val elapsedMsProvider: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    private val _state = MutableStateFlow(LockSessionState())
    val state: StateFlow<LockSessionState> = _state.asStateFlow()

    fun configure(
        enabled: Boolean,
        timeoutSeconds: Int,
        lockImmediately: Boolean = false,
    ) {
        _state.update {
            it.copy(
                isLockEnabled = enabled,
                timeoutSeconds = timeoutSeconds.coerceAtLeast(0),
                isLocked = enabled && (lockImmediately || it.isLocked),
                sessionGeneration = it.sessionGeneration + 1L,
                errorMessage = null,
            )
        }
    }

    fun lockNow() {
        _state.update {
            if (!it.isLockEnabled) {
                it
            } else {
                it.copy(isLocked = true, sessionGeneration = it.sessionGeneration + 1L, errorMessage = null)
            }
        }
    }

    fun onAppBackgrounded() {
        _state.update {
            if (!it.isLockEnabled) it else it.copy(lastBackgroundElapsedMs = elapsedMsProvider())
        }
    }

    fun onAppResumed() {
        val cur = _state.value
        if (!cur.isLockEnabled) return
        val bgAt = cur.lastBackgroundElapsedMs ?: return
        val elapsedSec = ((elapsedMsProvider() - bgAt).coerceAtLeast(0L)) / 1_000L
        if (elapsedSec >= cur.timeoutSeconds) {
            lockNow()
        }
    }

    fun isInCooldown(): Boolean = elapsedMsProvider() < _state.value.cooldownUntilElapsedMs

    fun remainingCooldownSeconds(): Long = ((_state.value.cooldownUntilElapsedMs - elapsedMsProvider()).coerceAtLeast(0L) + 999L) / 1_000L

    fun unlockWithGeneration(expectedGeneration: Long): Boolean {
        var unlocked = false
        _state.update {
            if (it.sessionGeneration == expectedGeneration && !isInCooldown()) {
                unlocked = true
                it.copy(
                    isLocked = false,
                    failedAttempts = 0,
                    cooldownUntilElapsedMs = 0L,
                    lastBackgroundElapsedMs = null,
                    errorMessage = null,
                )
            } else {
                it
            }
        }
        return unlocked
    }

    fun recordFailedAttempt(): Int {
        var nextAttempts = 0
        _state.update {
            nextAttempts = it.failedAttempts + 1
            val cooldownMs =
                when {
                    nextAttempts >= 8 -> 60_000L
                    nextAttempts >= 5 -> 30_000L
                    nextAttempts >= 3 -> 5_000L
                    else -> 0L
                }
            it.copy(
                failedAttempts = nextAttempts,
                cooldownUntilElapsedMs = if (cooldownMs > 0L) elapsedMsProvider() + cooldownMs else it.cooldownUntilElapsedMs,
                errorMessage = if (cooldownMs > 0L) "Too many attempts. Try again in ${cooldownMs / 1000}s." else "Incorrect PIN.",
            )
        }
        return nextAttempts
    }
}
