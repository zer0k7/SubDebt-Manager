package com.subdebt.nativeapp.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class PinHashEnvelope(
    val saltB64: String,
    val hashB64: String,
    val iterations: Int,
)

object PinHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val DEFAULT_ITERATIONS = 100_000
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256

    fun hashPin(
        pin: String,
        iterations: Int = DEFAULT_ITERATIONS,
    ): PinHashEnvelope {
        require(pin.length in 4..12) { "PIN must be 4 to 12 digits." }
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val derived = derive(pin.toCharArray(), salt, iterations)
        return PinHashEnvelope(
            saltB64 = Base64.getEncoder().encodeToString(salt),
            hashB64 = Base64.getEncoder().encodeToString(derived),
            iterations = iterations,
        )
    }

    fun verifyPin(
        pin: String,
        envelope: PinHashEnvelope,
    ): Boolean {
        if (envelope.iterations !in 50_000..500_000) return false
        val salt = runCatching { Base64.getDecoder().decode(envelope.saltB64) }.getOrNull() ?: return false
        val expected = runCatching { Base64.getDecoder().decode(envelope.hashB64) }.getOrNull() ?: return false
        if (salt.size < 16 || expected.isEmpty()) return false
        val actual = derive(pin.toCharArray(), salt, envelope.iterations)
        return MessageDigest.isEqual(actual, expected)
    }

    private fun derive(
        chars: CharArray,
        salt: ByteArray,
        iterations: Int,
    ): ByteArray {
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
