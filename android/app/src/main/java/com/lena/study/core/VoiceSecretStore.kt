package com.lena.study.core

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.InvalidKeyException
import java.security.KeyStore
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 使用 Android Keystore (AES-256-GCM + AAD) 在本机加密保存语音供应商令牌。
 * 密文文件位于私有目录并已从学习备份 JSON 与系统云备份/换机迁移中排除。
 */
class VoiceSecretStore(context: Context) {
    private val secretFile = File(context.applicationContext.filesDir, SECRET_FILE_NAME)

    init {
        runCatching {
            secretFile.parentFile?.listFiles { f ->
                f.isFile && f.name.startsWith("$SECRET_FILE_NAME.") && f.name.endsWith(".tmp")
            }?.forEach { runCatching { it.delete() } }
        }
    }

    companion object {
        const val SECRET_FILE_NAME = "lena_voice_secret_v1.bin"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "lena_voice_token_aes_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val FORMAT_VERSION_V1: Byte = 1
        private const val FORMAT_VERSION_V2: Byte = 2
        private const val FORMAT_VERSION_V3: Byte = 3
        private val V2_AAD = "lena.voice.token.v2".toByteArray(Charsets.UTF_8)
        private const val V3_AAD_PREFIX = "lena.voice.token.v3|"
        private const val GCM_TAG_BITS = 128
        private const val MAX_SECRET_BYTES = 16 * 1024L

        internal fun canonicalizeBoundBaseUrl(boundBaseUrl: String): String {
            val trimmed = boundBaseUrl.trim()
            if (trimmed.isEmpty()) return ""
            return runCatching { normalizeVoiceBaseUrl(trimmed) }.getOrElse {
                runCatching {
                    val uri = java.net.URI(trimmed)
                    val scheme = uri.scheme?.lowercase().orEmpty()
                    val host = uri.host?.lowercase().orEmpty()
                    if (scheme.isNotEmpty() && host.isNotEmpty()) {
                        val portPart = if (uri.port != -1) ":${uri.port}" else ""
                        val path = (uri.rawPath ?: "").trimEnd('/')
                        "$scheme://$host$portPart$path"
                    } else {
                        trimmed
                    }
                }.getOrDefault(trimmed)
            }
        }

        internal fun buildV3Aad(boundBaseUrl: String): ByteArray =
            (V3_AAD_PREFIX + canonicalizeBoundBaseUrl(boundBaseUrl)).toByteArray(Charsets.UTF_8)
    }

    @Synchronized
    fun hasSavedToken(): Boolean {
        if (!secretFile.exists() || secretFile.length() !in 18L..MAX_SECRET_BYTES) return false
        // 若 Keystore 明确返回别名不存在则不再报假阳性；Keystore 瞬时不可达时保留 true 避免误判
        return runCatching { getExistingKey() != null }.getOrDefault(true)
    }

    @Synchronized
    fun saveToken(token: String, boundBaseUrl: String = ""): Boolean {
        val clean = token.trim()
        if (clean.isEmpty()) {
            clearToken()
            return true
        }
        val cleanBound = canonicalizeBoundBaseUrl(boundBaseUrl)
        val useV3 = cleanBound.isNotEmpty()
        return runCatching {
            val cipher = try {
                Cipher.getInstance(TRANSFORMATION).apply {
                    init(Cipher.ENCRYPT_MODE, getOrCreateKey())
                }
            } catch (_: KeyPermanentlyInvalidatedException) {
                deleteKeyAlias()
                Cipher.getInstance(TRANSFORMATION).apply {
                    init(Cipher.ENCRYPT_MODE, getOrCreateKey())
                }
            } catch (_: InvalidKeyException) {
                deleteKeyAlias()
                Cipher.getInstance(TRANSFORMATION).apply {
                    init(Cipher.ENCRYPT_MODE, getOrCreateKey())
                }
            }
            cipher.updateAAD(if (useV3) buildV3Aad(cleanBound) else V2_AAD)
            val iv = cipher.iv
            require(iv.size in 1..64) { "Invalid IV size" }
            val encrypted = cipher.doFinal(clean.toByteArray(Charsets.UTF_8))
            val payload = ByteArray(2 + iv.size + encrypted.size)
            payload[0] = if (useV3) FORMAT_VERSION_V3 else FORMAT_VERSION_V2
            payload[1] = iv.size.toByte()
            System.arraycopy(iv, 0, payload, 2, iv.size)
            System.arraycopy(encrypted, 0, payload, 2 + iv.size, encrypted.size)
            writeAtomicBytes(payload)
            true
        }.getOrDefault(false)
    }

    @Synchronized
    fun loadToken(expectedBaseUrl: String = ""): String? {
        if (!secretFile.exists()) return null
        if (secretFile.length() !in 18L..MAX_SECRET_BYTES) {
            clearToken()
            return null
        }
        val cleanExpected = canonicalizeBoundBaseUrl(expectedBaseUrl)
        return try {
            val raw = secretFile.readBytes()
            val ver = raw.getOrNull(0)
            if (raw.size < 18 || (ver != FORMAT_VERSION_V1 && ver != FORMAT_VERSION_V2 && ver != FORMAT_VERSION_V3)) {
                clearToken()
                return null
            }
            if (ver != FORMAT_VERSION_V3) {
                // 旧版 V1/V2 密文未绑定供应商地址，无法安全证明归属；主动清理并要求用户重新绑定 V3 密文
                clearToken()
                return null
            }
            if (cleanExpected.isEmpty()) return null
            val ivLen = raw[1].toInt() and 0xFF
            if (ivLen < 8 || raw.size <= 2 + ivLen + 16) {
                clearToken()
                return null
            }
            val iv = raw.copyOfRange(2, 2 + ivLen)
            val ciphertext = raw.copyOfRange(2 + ivLen, raw.size)
            val key = getExistingKey()
            if (key == null) {
                // Keystore 正常响应但别名已永久丢失，清理孤立密文避免 hasSavedToken() 假阳性
                clearToken()
                return null
            }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(buildV3Aad(cleanExpected))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8).trim().ifEmpty { null }
        } catch (_: AEADBadTagException) {
            // 仅在认证标签明确损坏/密钥轮换不匹配时清理密文，避免瞬时 Keystore 服务异常误删用户令牌
            clearToken()
            null
        } catch (_: KeyPermanentlyInvalidatedException) {
            clearToken()
            null
        } catch (_: Throwable) {
            null
        }
    }

    private fun deleteKeyAlias() {
        runCatching {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            if (ks.containsAlias(KEY_ALIAS)) ks.deleteEntry(KEY_ALIAS)
        }
    }

    @Synchronized
    fun clearToken() {
        runCatching {
            if (secretFile.exists()) secretFile.delete()
        }
        deleteKeyAlias()
    }

    private fun getExistingKey(): SecretKey? {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        return (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    private fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val builder = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            builder.setUnlockedDeviceRequired(true)
        }
        gen.init(builder.build())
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
