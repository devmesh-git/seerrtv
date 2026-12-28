package ca.devmesh.seerrtv.data

import android.content.Context
import android.content.SharedPreferences
import java.net.Socket
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import okhttp3.OkHttpClient

/**
 * HTTPS trust for the Seerr server, browser style: Android's normal certificate and hostname
 * checks first, then any certificate the user chose to trust after seeing it (a home server with
 * a self-signed certificate). Exceptions are stored per host and certificate (SHA-256 of the
 * leaf), so a different certificate, such as one presented by an attacker, is rejected and asked
 * about again, and a certificate trusted for one host is not accepted for another.
 *
 * Only the Seerr clients use this. The updater keeps the platform's strict checks.
 */
object ServerCertificateTrust {
    private const val PREFS_NAME = "SeerrTVCertificateTrust"
    private const val KEY_TRUSTED = "trusted_certificates"
    private const val LAST_USED_RESOLUTION_MS = 60 * 60 * 1000L

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var cache: List<TrustedCertificate>? = null

    /** A certificate the user chose to trust for [host], and when it was added and last used. */
    data class TrustedCertificate(
        val host: String,
        val fingerprint: String,
        val issuedTo: String,
        val expiresAt: Long,
        val addedAt: Long,
        val lastUsedAt: Long
    )

    /** A server certificate that failed Android's checks, and the host that presented it. */
    data class Untrusted(val host: String, val certificate: X509Certificate)

    /**
     * The last rejected certificate per host. A hostname mismatch surfaces as an
     * SSLPeerUnverifiedException that does not carry the certificate, so the checks record it
     * here for the prompt to show.
     */
    private val lastRejected = java.util.concurrent.ConcurrentHashMap<String, X509Certificate>()

    private val _rejections = MutableSharedFlow<Untrusted>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    /** Every certificate the checks turn down, as it happens, so the app can ask while it is open. */
    val rejections: SharedFlow<Untrusted> = _rejections

    private fun reject(host: String, certificate: X509Certificate) {
        lastRejected[host] = certificate
        _rejections.tryEmit(Untrusted(host, certificate))
    }

    private val system: X509TrustManager by lazy {
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(null as KeyStore?) }
            .trustManagers.filterIsInstance<X509TrustManager>().first()
    }

    internal val trustManager = object : X509ExtendedTrustManager() {
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) =
            // No host to match an exception against, so only Android's own checks apply.
            system.checkServerTrusted(chain, authType)

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) =
            orTrusted(chain, (socket as? SSLSocket)?.handshakeSession?.peerHost) {
                (system as? X509ExtendedTrustManager)?.checkServerTrusted(chain, authType, socket)
                    ?: system.checkServerTrusted(chain, authType)
            }

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) =
            orTrusted(chain, engine?.peerHost) {
                (system as? X509ExtendedTrustManager)?.checkServerTrusted(chain, authType, engine)
                    ?: system.checkServerTrusted(chain, authType)
            }

        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) =
            system.checkClientTrusted(chain, authType)

        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) =
            system.checkClientTrusted(chain, authType)

        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) =
            system.checkClientTrusted(chain, authType)

        override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers
    }

    private val hostnameVerifier = HostnameVerifier { host, session ->
        if (HttpsURLConnection.getDefaultHostnameVerifier().verify(host, session)) return@HostnameVerifier true
        val leaf = runCatching { session.peerCertificates.firstOrNull() as? X509Certificate }.getOrNull()
            ?: return@HostnameVerifier false
        isTrusted(host, leaf).also { if (!it) reject(host, leaf) }
    }

    private inline fun orTrusted(chain: Array<out X509Certificate>?, host: String?, platformCheck: () -> Unit) {
        try {
            platformCheck()
        } catch (e: CertificateException) {
            val leaf = chain?.firstOrNull() ?: throw e
            if (host == null) throw e
            if (isTrusted(host, leaf)) return
            reject(host, leaf)
            throw e
        }
    }

    /** Installs these checks on [builder]. */
    fun apply(builder: OkHttpClient.Builder, context: Context): OkHttpClient.Builder {
        prefs(context)
        val sslContext = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustManager), null) }
        return builder
            .sslSocketFactory(sslContext.socketFactory, trustManager)
            .hostnameVerifier(hostnameVerifier)
    }

    /**
     * The untrusted certificate [host] presented when [error] happened, or null when [error] is
     * not a certificate failure (server down, timeout, HTTP error).
     */
    fun untrustedCertificateFor(error: Throwable?, host: String?): Untrusted? {
        if (host == null) return null
        var cause = error
        while (cause != null) {
            if (cause is SSLPeerUnverifiedException || cause is CertificateException) {
                val certificate = lastRejected[host]?.takeUnless { isTrusted(host, it) } ?: return null
                return Untrusted(host, certificate)
            }
            cause = cause.cause
        }
        return null
    }

    fun trust(context: Context, untrusted: Untrusted) {
        prefs(context)
        remember(untrusted)
    }

    /** Adds [untrusted] to the trusted list; saved once [prefs] has been set up. */
    internal fun remember(untrusted: Untrusted) {
        val now = System.currentTimeMillis()
        val entry = TrustedCertificate(
            host = untrusted.host.lowercase(),
            fingerprint = fingerprint(untrusted.certificate),
            issuedTo = issuedTo(untrusted.certificate),
            expiresAt = untrusted.certificate.notAfter.time,
            addedAt = now,
            lastUsedAt = now
        )
        // commit, not apply: the retry that follows reads it straight away on another thread.
        update(commit = true) { list -> list.filterNot { it.matches(entry.host, entry.fingerprint) } + entry }
    }

    /** Trusted certificates, most recently used first. */
    fun trustedCertificates(context: Context): List<TrustedCertificate> {
        prefs(context)
        return entries().sortedByDescending { it.lastUsedAt }
    }

    fun remove(context: Context, certificate: TrustedCertificate) {
        prefs(context)
        update(commit = true) { list -> list.filterNot { it.matches(certificate.host, certificate.fingerprint) } }
    }

    /** Who the certificate was issued to, when it expires and its fingerprint, for the prompt. */
    fun describe(context: Context, untrusted: Untrusted): String {
        val certificate = untrusted.certificate
        return context.getString(
            ca.devmesh.seerrtv.R.string.certificate_details,
            issuedTo(certificate),
            formatDate(certificate.notAfter.time),
            fingerprint(certificate)
        )
    }

    fun formatDate(millis: Long): String =
        java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(millis))

    private fun issuedTo(certificate: X509Certificate): String {
        val subject = certificate.subjectX500Principal.name
        return subject.split(",").map { it.trim() }
            .firstOrNull { it.startsWith("CN=", ignoreCase = true) }?.substring(3) ?: subject
    }

    /** SHA-256 of the certificate as colon-separated hex, as browsers show it. */
    fun fingerprint(certificate: X509Certificate): String =
        MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
            .joinToString(":") { "%02X".format(it) }

    private fun TrustedCertificate.matches(host: String, fingerprint: String) =
        this.host == host.lowercase() && this.fingerprint == fingerprint

    /** Whether the user trusted [certificate] for [host]; records the use, at most hourly. */
    internal fun isTrusted(host: String, certificate: X509Certificate): Boolean {
        val fingerprint = fingerprint(certificate)
        val entry = entries().firstOrNull { it.matches(host, fingerprint) } ?: return false
        val now = System.currentTimeMillis()
        if (now - entry.lastUsedAt >= LAST_USED_RESOLUTION_MS) {
            update(commit = false) { list ->
                list.map { if (it.matches(host, fingerprint)) it.copy(lastUsedAt = now) else it }
            }
        }
        return true
    }

    private fun entries(): List<TrustedCertificate> =
        cache ?: synchronized(this) { cache ?: load().also { if (prefs != null) cache = it } }

    private fun update(commit: Boolean, change: (List<TrustedCertificate>) -> List<TrustedCertificate>) =
        synchronized(this) {
            val updated = change(entries())
            cache = updated
            val editor = prefs?.edit()?.putString(KEY_TRUSTED, toJson(updated)) ?: return@synchronized
            if (commit) editor.commit() else editor.apply()
        }

    private fun load(): List<TrustedCertificate> {
        val json = prefs?.getString(KEY_TRUSTED, null) ?: return emptyList()
        return runCatching {
            val array = org.json.JSONArray(json)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                TrustedCertificate(
                    host = o.getString("host"),
                    fingerprint = o.getString("sha256"),
                    issuedTo = o.optString("issuedTo"),
                    expiresAt = o.optLong("expiresAt"),
                    addedAt = o.optLong("addedAt"),
                    lastUsedAt = o.optLong("lastUsedAt")
                )
            }
        }.getOrElse { emptyList() }
    }

    private fun toJson(list: List<TrustedCertificate>): String =
        org.json.JSONArray(list.map {
            org.json.JSONObject()
                .put("host", it.host)
                .put("sha256", it.fingerprint)
                .put("issuedTo", it.issuedTo)
                .put("expiresAt", it.expiresAt)
                .put("addedAt", it.addedAt)
                .put("lastUsedAt", it.lastUsedAt)
        }).toString()

    private fun prefs(context: Context): SharedPreferences =
        prefs ?: context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .also { prefs = it }
}
