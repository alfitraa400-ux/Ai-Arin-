package com.example.arinai.security

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Base64
import androidx.core.content.ContextCompat
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class SecurityEngine(private val context: Context) {

    private fun getOrCreateMasterKeyBytes(): ByteArray {
        val secDir = File(context.filesDir, "ArinAI/Security").apply { mkdirs() }
        val keyFile = File(secDir, "arin_master.key")
        if (keyFile.exists()) {
            val existing = runCatching { Base64.decode(keyFile.readText(), Base64.NO_WRAP) }.getOrNull()
            if (existing != null && existing.size == 32) return existing
        }
        val fresh = ByteArray(32)
        SecureRandom().nextBytes(fresh)
        keyFile.writeText(Base64.encodeToString(fresh, Base64.NO_WRAP))
        return fresh
    }

    private fun deriveUserKey(userId: String): SecretKeySpec {
        val master = getOrCreateMasterKeyBytes()
        val digest = MessageDigest.getInstance("SHA-256").apply {
            update(master)
            update(userId.toByteArray(Charsets.UTF_8))
        }.digest()
        return SecretKeySpec(digest, "AES")
    }

    fun encryptPayload(userId: String, plainText: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val iv = ByteArray(12)
        SecureRandom().nextBytes(iv)
        cipher.init(Cipher.ENCRYPT_MODE, deriveUserKey(userId), GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = iv + encrypted
        return "ARIN_ENC_V1:" + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decryptPayload(userId: String, payload: String): String {
        if (!payload.startsWith("ARIN_ENC_V1:")) return payload
        val raw = Base64.decode(payload.removePrefix("ARIN_ENC_V1:"), Base64.NO_WRAP)
        if (raw.size <= 12) throw IllegalArgumentException("Format backup terenkripsi tidak valid")
        val iv = raw.copyOfRange(0, 12)
        val cipherText = raw.copyOfRange(12, raw.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, deriveUserKey(userId), GCMParameterSpec(128, iv))
        return cipher.doFinal(cipherText).toString(Charsets.UTF_8)
    }

    fun hasMicrophonePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }
}
