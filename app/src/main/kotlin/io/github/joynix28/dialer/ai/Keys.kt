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
    enum class Name { GEMINI, GROQ, MISTRAL, CLOUDFLARE_ACCOUNT, CLOUDFLARE_TOKEN, PHONEBLOCK, GROK }

    private val sp = ctx.getSharedPreferences("keys", Context.MODE_PRIVATE)
    private val _known = MutableStateFlow(Name.entries.filter { sp.contains(it.name) }.toSet())
    private val _counts = MutableStateFlow(Name.entries.associateWith { count(it) })

    /** The first one keeps the name it had when there was only one. */
    private fun slot(n: Name, i: Int) = if (i == 0) n.name else "${n.name}.${i + 1}"
    private fun count(n: Name) = (0 until MOST).takeWhile { sp.contains(slot(n, it)) }.size
    private fun changed() { _known.value = Name.entries.filter { sp.contains(it.name) }.toSet(); _counts.value = Name.entries.associateWith { count(it) } }

    /** How many keys of each kind, without reading them. */
    val counts: StateFlow<Map<Name, Int>> = _counts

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

    fun get(n: Name, i: Int = 0): String? = runCatching {
        val raw = Base64.decode(sp.getString(slot(n, i), null) ?: return null, Base64.NO_WRAP)
        val c = Cipher.getInstance(MODE).apply { init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, raw, 0, IV)) }
        String(c.doFinal(raw, IV, raw.size - IV), Charsets.UTF_8)
    }.getOrNull()?.takeIf { it.isNotBlank() }

    /** @return false when the phone's key store refuses to work. */
    fun set(n: Name, value: String, i: Int = 0): Boolean = runCatching {
        val v = value.trim()
        if (v.isEmpty()) sp.edit().remove(slot(n, i)).apply() else {
            val c = Cipher.getInstance(MODE).apply { init(Cipher.ENCRYPT_MODE, secret) }
            sp.edit().putString(slot(n, i), Base64.encodeToString(c.iv + c.doFinal(v.toByteArray()), Base64.NO_WRAP)).apply()
        }
        changed()
    }.isSuccess

    enum class Added { YES, FULL, TWICE, REFUSED }

    /** One more, after the others. */
    fun add(n: Name, value: String): Added {
        val v = value.trim()
        val c = count(n)
        return when {
            v.isEmpty() -> Added.REFUSED
            (0 until c).any { get(n, it) == v } -> Added.TWICE
            c >= MOST -> Added.FULL
            else -> if (set(n, v, c)) Added.YES else Added.REFUSED
        }
    }

    /** The following ones move up. They stay encrypted on the way. */
    fun remove(n: Name, i: Int) {
        val c = count(n)
        if (i !in 0 until c) return
        val e = sp.edit()
        for (k in i until c - 1) e.putString(slot(n, k), sp.getString(slot(n, k + 1), null))
        e.remove(slot(n, c - 1)).apply()
        changed()
    }

    companion object {
        /** Keys of one kind. */
        const val MOST = 5
        private const val ALIAS = "joynix-keys"
        private const val MODE = "AES/GCM/NoPadding"
        private const val IV = 12
    }
}
