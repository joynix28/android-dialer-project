// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.adb

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.conscrypt.Conscrypt
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.Security
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.TimeoutException

/**
 * The identity of the app for the debugging of this phone: its key, and how it gives it once with the six digits. What is
 * said afterwards goes through an [AdbLine]. The library could hold a connection here as well: it never does, one that got
 * stuck would stay for the life of the app.
 */
class AdbManager private constructor(context: Context) : AbsAdbConnectionManager() {
    private val appContext = context.applicationContext
    private val identityDir = File(appContext.filesDir, "adb").apply { mkdirs() }
    private val keyFile = File(identityDir, "adb_key.pkcs8")
    private val certFile = File(identityDir, "adb_cert.der")

    private val privateKey: PrivateKey
    private val certificate: Certificate

    init {
        ensureConscrypt()
        setApi(Build.VERSION.SDK_INT)
        // One that cannot be read any more (the phone went out while it was written) is made again: the phone then asks for a code.
        val (key, card) = runCatching(::read).getOrElse { generateIdentity(); read() }
        privateKey = key
        certificate = card
    }

    private fun read(): Pair<PrivateKey, Certificate> =
        KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes())) to
            certFile.inputStream().use { CertificateFactory.getInstance("X.509").generateCertificate(it) }

    override fun getPrivateKey(): PrivateKey = privateKey
    override fun getCertificate(): Certificate = certificate
    override fun getDeviceName(): String = NAME

    /** @throws Exception why the phone did not take the code. */
    fun pairLocal(port: Int, code: String, ms: Long): Boolean {
        ensureConscrypt()
        // The one that got no answer keeps its lock: the next one has to be another.
        return try { AdbLine.timed(ms) { pair(AdbDiscovery.LOOPBACK, port, code) } } catch (e: TimeoutException) { instance = null; throw e }
    }

    /** A new one each time, see [AdbLine]. @throws Exception why it does not open. */
    fun open(port: Int, ms: Long, strict: Boolean = false): AdbLine {
        ensureConscrypt()
        return AdbLine.open(port, privateKey, certificate, Build.VERSION.SDK_INT, NAME, ms, strict)
    }

    private fun generateIdentity() {
        val keyPair: KeyPair = KeyPairGenerator.getInstance("RSA").apply {
            initialize(2048)
        }.generateKeyPair()
        val cert = selfSignedCertificate(keyPair)
        write(keyFile, keyPair.private.encoded)
        write(certFile, cert.encoded)
    }

    /** Whole, or not at all. */
    private fun write(f: File, b: ByteArray) {
        val t = File(f.path + ".new")
        t.writeBytes(b)
        if (!t.renameTo(f)) f.writeBytes(b)
    }

    private fun selfSignedCertificate(keyPair: KeyPair): X509Certificate {
        val provider = BouncyCastleProvider()
        val name = X500Name("CN=joynix-phone, OU=adb, O=joynix28")
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            name,
            BigInteger.valueOf(now),
            Date(now - 24L * 60L * 60L * 1000L),
            Date(now + 20L * 365L * 24L * 60L * 60L * 1000L),
            name,
            keyPair.public,
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA")
            .setProvider(provider)
            .build(keyPair.private)
        return JcaX509CertificateConverter()
            .setProvider(provider)
            .getCertificate(builder.build(signer))
    }

    companion object {
        /** In the list of Android's own page about wireless debugging. */
        private const val NAME = "joynix-phone"
        @Volatile private var instance: AdbManager? = null

        fun getInstance(context: Context): AdbManager =
            instance ?: synchronized(this) {
                instance ?: AdbManager(context.applicationContext).also { instance = it }
            }

        private fun ensureConscrypt() {
            runCatching {
                val provider = Conscrypt.newProvider()
                if (Security.getProvider(provider.name) == null) {
                    Security.insertProviderAt(provider, 1)
                }
            }
        }
    }
}
