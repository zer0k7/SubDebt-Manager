package com.subdebt.nativeapp

import com.subdebt.nativeapp.backup.ExpoVault
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.GeneralSecurityException

class ExpoVaultCompatibilityTest {
    private fun vault() =
        JSONObject()
            .put("type", "subdebt_encrypted_vault")
            .put("version", 1)
            .put("kdf", "PBKDF2-SHA256")
            .put("iterations", 100000)
            .put("salt", "000102030405060708090a0b0c0d0e0f")
            .put("iv", "101112131415161718191a1b")
            .put("ciphertext", "vQz/e2Vq7KwsDPPmkjsDSh14CiAk+q1aKG92a09fOdeXu4x6rjwhmKbB/WyRc6mVEwZ/9cm9tu+FUmTIYLicCuSGAuGuVgDQyg==")

    @Test
    fun opensOriginalEnvelopeAndRejectsWrongPasswordOrTampering() {
        val payload = """{"version":"2.20.0","schemaVersion":5,"dailySpending":[]}"""
        assertEquals(payload, ExpoVault.decrypt(vault(), "sample-vault"))
        assertTrue(runCatching { ExpoVault.decrypt(vault(), "incorrect") }.exceptionOrNull() is GeneralSecurityException)
        val tampered = vault()
        tampered.put("ciphertext", "A" + tampered.getString("ciphertext").drop(1))
        assertTrue(runCatching { ExpoVault.decrypt(tampered, "sample-vault") }.exceptionOrNull() is GeneralSecurityException)
        assertTrue(runCatching { ExpoVault.decrypt(vault().put("version", 2), "sample-vault") }.isFailure)
    }

    @Test
    fun decryptsLineWrappedBase64Ciphertext() {
        val payload = """{"version":"2.20.0","schemaVersion":5,"dailySpending":[]}"""
        val raw = vault().getString("ciphertext")
        val wrapped = raw.chunked(24).joinToString("\r\n") + "\r\n"
        assertEquals(payload, ExpoVault.decrypt(vault().put("ciphertext", wrapped), "sample-vault"))
    }
}
