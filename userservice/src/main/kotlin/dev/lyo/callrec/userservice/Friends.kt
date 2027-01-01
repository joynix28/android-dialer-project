// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.userservice

import android.content.pm.PackageManager

/**
 * Other apps of ours that keep their own signing key. They may ask for the link and have their own part started by it,
 * nothing else: every other call still goes through the check of the signature.
 * What is started is the code of that app, with the rights of the shell, as with Shizuku.
 */
object Friends {
    /** Package, then the SHA-256 of the certificate that signs it. Both have to match. */
    private val known = mapOf(
        // Open Flow, https://github.com/joynix28/Open-Flow
        "com.botillon.flowscribe" to "5cef64a5ca267dbbf497407a0202146c839ca8b05eaf38327fd42799911077dd",
    )

    /** The package of the friend behind this [uid], or null. */
    fun of(pm: PackageManager, uid: Int): String? = known.entries.firstOrNull { (app, cert) ->
        pm.getPackagesForUid(uid).orEmpty().contains(app) &&
            runCatching { pm.hasSigningCertificate(app, cert.chunked(2).map { it.toInt(16).toByte() }.toByteArray(), PackageManager.CERT_INPUT_SHA256) }.getOrDefault(false)
    }?.key
}
