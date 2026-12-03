// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SecretStore @Inject constructor() {
    @Synchronized private fun key(alias: String, algorithm: String): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val hmac = algorithm == KeyProperties.KEY_ALGORITHM_HMAC_SHA256
        val purpose = if (hmac) KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            else KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        val spec = KeyGenParameterSpec.Builder(alias, purpose).setKeySize(256)
        if (!hmac) spec.setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        return KeyGenerator.getInstance(algorithm, "AndroidKeyStore").apply { init(spec.build()) }.generateKey()
    }
    fun seal(value: String, context: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key("azin.aes.v1", KeyProperties.KEY_ALGORITHM_AES))
        cipher.updateAAD(context.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        check(iv.size == 12)
        return Base64.encodeToString(iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }
    fun open(value: String, context: String): String {
        val bytes = Base64.decode(value, Base64.NO_WRAP); require(bytes.size >= 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key("azin.aes.v1", KeyProperties.KEY_ALGORITHM_AES), GCMParameterSpec(128, bytes.copyOfRange(0,12)))
        cipher.updateAAD(context.toByteArray(Charsets.UTF_8))
        return cipher.doFinal(bytes.copyOfRange(12, bytes.size)).toString(Charsets.UTF_8)
    }
    fun fingerprint(canonical: String): String = Mac.getInstance("HmacSHA256").run {
        init(key("azin.hmac.v1", KeyProperties.KEY_ALGORITHM_HMAC_SHA256))
        Base64.encodeToString(doFinal(canonical.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP or Base64.URL_SAFE)
    }
}
