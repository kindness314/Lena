package com.lena.study.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 使用 Android Keystore (AES-256-GCM) 在本机加密保存语音供应商令牌。
 * 密文文件位于私有目录并已从学习备份 JSON 与系统云备份/换机迁移中排除。
 */
class VoiceSecretStore(context: Context) {
    private val secretFile = File(context.applicationContext.filesDir, SECRET_FILE_NAME)

    companion object {
        const val SECRET_FILE_NAME = "lena_voice_secret_v1.bin"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "lena_voice_token_aes_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val FORMAT_VERSION: Byte = 1
        private const val GCM_TAG_BITS = 128
    }

    @Synchronized
    fun hasSavedToken(): Boolean = secretFile.exists() && secretFile.length() > 16L

    @Synchronized
    fun saveToken(token: String): Boolean {
        val clean = token.trim()
        if (clean.isEmpty()) {
            clearToken()
            return true
        }
        return runCatching {
            val key = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            require(iv.size in 1..64) { "Invalid IV size" }
            val encrypted = cipher.doFinal(clean.toByteArray(Charsets.UTF_8))
            val payload = ByteArray(2 + iv.size + encrypted.size)
            payload[0] = FORMAT_VERSION
            payload[1] = iv.size.toByte()
            System.arraycopy(iv, 0, payload, 2, iv.size)
            System.arraycopy(encrypted, 0, payload, 2 + iv.size, encrypted.size)
            writeAtomicBytes(payload)
            true
        }.getOrDefault(false)
    }

    @Synchronized
    fun loadToken(): String? {
        if (!secretFile.exists()) return null
        return runCatching {
            val raw = secretFile.readBytes()
            if (raw.size < 18 || raw[0] != FORMAT_VERSION) {
                clearToken()
                return null
            }
            val ivLen = raw[1].toInt() and 0xFF
            if (ivLen < 8 || raw.size <= 2 + ivLen + 16) {
                clearToken()
                return null
            }
            val iv = raw.copyOfRange(2, 2 + ivLen)
            val ciphertext = raw.copyOfRange(2 + ivLen, raw.size)
            val key = getExistingKey() ?: run {
                clearToken()
                return null
            }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8).trim().ifEmpty { null }
        }.getOrElse {
            clearToken()
            null
        }
    }

    @Synchronized
    fun clearToken() {
        runCatching {
            if (secretFile.exists()) secretFile.delete()
        }
    }

    private fun getExistingKey(): SecretKey? {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        return (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    private fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    private fun writeAtomicBytes(bytes: ByteArray) {
        val parent = secretFile.parentFile ?: return
        if (!parent.exists()) parent.mkdirs()
        val tmp = File(parent, "${secretFile.name}.${UUID.randomUUID()}.tmp")
        try {
            FileOutputStream(tmp).use { fos ->
                fos.write(bytes)
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            try {
                Files.move(tmp.toPath(), secretFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), secretFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (err: Throwable) {
            runCatching { tmp.delete() }
            throw err
        }
    }
}
