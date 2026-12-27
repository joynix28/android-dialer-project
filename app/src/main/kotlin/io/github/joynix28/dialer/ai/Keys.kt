// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Keys typed by the user for services of their choice. Encrypted with a key that never leaves the
 * phone's secure hardware; never written in the backup file, never sent anywhere but to the service
 * they belong to.
 */
class Keys(ctx: Context) {
    enum class Name { GEMINI, GROQ, CLOUDFLARE_ACCOUNT, CLOUDFLARE_TOKEN, PHONEBLOCK }

    private val sp = ctx.getSharedPreferences("keys", Context.MODE_PRIVATE)
    private val _known = MutableStateFlow(Name.entries.filter { sp.contains(it.name) }.toSet())

    /** Which keys exist, without reading them. */
    val known: StateFlow<Set<Name>> = _known

    private val secret: SecretKey by lazy {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build(),
            )
        }.generateKey()
    }

    fun get(n: Name): String? = runCatching {
        val raw = Base64.decode(sp.getString(n.name, null) ?: return null, Base64.NO_WRAP)
        val c = Cipher.getInstance(MODE).apply { init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, raw, 0, IV)) }
        String(c.doFinal(raw, IV, raw.size - IV), Charsets.UTF_8)
    }.getOrNull()?.takeIf { it.isNotBlank() }

    /** @return false when the phone's key store refuses to work. */
    fun set(n: Name, value: String): Boolean = runCatching {
        val v = value.trim()
        if (v.isEmpty()) sp.edit().remove(n.name).apply() else {
            val c = Cipher.getInstance(MODE).apply { init(Cipher.ENCRYPT_MODE, secret) }
            sp.edit().putString(n.name, Base64.encodeToString(c.iv + c.doFinal(v.toByteArray()), Base64.NO_WRAP)).apply()
        }
        _known.value = if (v.isEmpty()) _known.value - n else _known.value + n
    }.isSuccess

    private companion object {
        const val ALIAS = "joynix-keys"
        const val MODE = "AES/GCM/NoPadding"
        const val IV = 12
    }
}
