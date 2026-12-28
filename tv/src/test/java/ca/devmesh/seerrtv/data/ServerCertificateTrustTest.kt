package ca.devmesh.seerrtv.data

import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Drives the trust manager the Seerr client's TLS handshake calls, with two self-signed
 * certificates (server-a.local and server-b.local) that Android's own checks reject.
 */
class ServerCertificateTrustTest {

    private fun cert(pem: String): X509Certificate =
        CertificateFactory.getInstance("X.509")
            .generateCertificate(pem.trimIndent().byteInputStream()) as X509Certificate

    private val certA = cert(
        """
        -----BEGIN CERTIFICATE-----
        MIIC8jCCAdqgAwIBAgIUScHifE2sR1BbNf1u2Nfoz0aY1wowDQYJKoZIhvcNAQEL
        BQAwGTEXMBUGA1UEAwwOc2VydmVyLWEubG9jYWwwHhcNMjYxMjEwMTQzNDQ0WhcN
        MzYxMjA3MTQzNDQ0WjAZMRcwFQYDVQQDDA5zZXJ2ZXItYS5sb2NhbDCCASIwDQYJ
        KoZIhvcNAQEBBQADggEPADCCAQoCggEBAOFlCziT2eleh9a1E05/+sjhAMq8dfIW
        KqbZpKRrK1Al+i/0gYVUIQST+xmcPrIU7xlB6aBg9HTDpjVL+fJXCGLiqLl6ux6G
        0BbFCpe4KPL8K2xSYGR8ji+8hyURsgRkxjI/adZ7mOvuDcj6j07SX1xp6JUB2bkD
        zl15aWDLxcyuB15dsv/JI0AlD/0mjLpRJ/K2E5fIDVhO7sDo4c36Jdg8ZrsXN2Q/
        UKnjd1USm3bQZHuQDwIlQ0PZFNa+k9TOyTtzILvMR5GoA/uLoM5mGlTkFMRQERur
        8jk6qa+x27Q7k2FtBwJOZS6FDNwtV0n6SKlYCzCdUJxx6+lzAYlTv5cCAwEAAaMy
        MDAwHQYDVR0OBBYEFN1ZUOvL43MKJeZilG5O54Rch4TXMA8GA1UdEwEB/wQFMAMB
        Af8wDQYJKoZIhvcNAQELBQADggEBAIo4fLaYAK5A/6rR5I8IMck32ZDNItqBQFr/
        bX4nU+zhkCvw3eod0NcJu1MPWNC8TuWMbiLmXYiX2LUlTNo4rQ7uInyjGB/E5SsJ
        uQzNVGeTFDjmtJF3o/4ZoN8AQV5hlfZAbjm4zm4FX4ImnoqrSXLZDasJCetcuhqk
        MoEoR57SwSKk6dCB9842S9I3b6ud8P/hlCfN8U7EaqzBS79rpkjq0CkQNWKyTYwH
        +ZQe8m6gR9KNEIy/KsNRAsTQmGOpgcFOTStlEyxop2JTVjD+BmQXeEvRVIPQbAH0
        hCxHlUeYgvogm6Ozi6zJrywSRhKu23vhU6HgCinETnN2eyGSMqo=
        -----END CERTIFICATE-----
        """
    )

    private val certB = cert(
        """
        -----BEGIN CERTIFICATE-----
        MIIC8jCCAdqgAwIBAgIUCISWO5U47qwoMwA0tGUqscaMBgswDQYJKoZIhvcNAQEL
        BQAwGTEXMBUGA1UEAwwOc2VydmVyLWIubG9jYWwwHhcNMjYxMjEwMTQzNDQ0WhcN
        MzYxMjA3MTQzNDQ0WjAZMRcwFQYDVQQDDA5zZXJ2ZXItYi5sb2NhbDCCASIwDQYJ
        KoZIhvcNAQEBBQADggEPADCCAQoCggEBAKmEwLtpWhqgnvi1yaavDO6VAAoNHLq5
        3jtephDYRmY5MJ12sbGhVYqE7134gMNgKPuYX65+kAAxT2/YralaDeVJ7Wqf6lVi
        XkIi+nJphtdIWJNgdLG9gHJcXcEj7G/c9ccuPeeqO+3EJhN36wMWW+RAi6y2DYWh
        sLcsueaXApbCPEnUsUmb89HKXOWsjiHay4hYQX2LDHAZL2FcIL9dBgbAQbH8zUq6
        HWK34vXfbTXMt5XcBzhibimxL9n2+jz7Rpo8XmXGXbUX234l2L3v1hqoHSAWl2rl
        1G3v9mZnr5G/sLWRbQpfnLfTLdN2u0mNy3A8UzF50xnhk2UTAelzmXkCAwEAAaMy
        MDAwHQYDVR0OBBYEFHt8U+cHZsnrTPj2NIk2ZdcyfzkDMA8GA1UdEwEB/wQFMAMB
        Af8wDQYJKoZIhvcNAQELBQADggEBAIXJgLe3LOwTSIASpHYiMAytOglaZPEYqEji
        Zqucydor8A41kPZHVAMek11079i/o0aHb0xyxJ5p+5bLX5svQTRy/LDMPaRRjQwE
        QX2W/xDhnN9ZS9rlOdYdEgzrGVut4R3M46zYHJMOMGdVksXS8C/7GU2mjnLrjZvA
        wxvhoyBH7tc3ii7aMISZdpcyEsUHE35IkwHu26imQtiuXwfANtld6ZzLjZl6Dj91
        FkKZdkpXoRB6Iuvy3khlWtjEoVMmDUBginZYSUNT2PHz40v2dNahUDLGe9sdjty4
        5FdskN5zNvvDM8xDLH3bwRH7ivB1CgBb3omCT7CGL+HaMsD8RhE=
        -----END CERTIFICATE-----
        """
    )

    /** Runs the handshake check as it happens for a connection to [host]. */
    private fun check(certificate: X509Certificate, host: String) {
        val engine = SSLContext.getDefault().createSSLEngine(host, 443)
        ServerCertificateTrust.trustManager.checkServerTrusted(arrayOf(certificate), "RSA", engine)
    }

    @Test
    fun unknownSelfSignedCertificate_isRejected() {
        assertThrows(CertificateException::class.java) { check(certB, "untrusted-host.local") }
    }

    @Test
    fun trustedCertificate_isAcceptedForItsHost_caseInsensitive() {
        ServerCertificateTrust.remember(ServerCertificateTrust.Untrusted("Server-A.local", certA))
        check(certA, "server-a.local")
    }

    @Test
    fun trustedCertificate_isRejectedForAnotherHost() {
        ServerCertificateTrust.remember(ServerCertificateTrust.Untrusted("home-a.local", certA))
        assertThrows(CertificateException::class.java) { check(certA, "other-host.local") }
    }

    @Test
    fun differentCertificateForATrustedHost_isRejected() {
        ServerCertificateTrust.remember(ServerCertificateTrust.Untrusted("home-b.local", certA))
        assertThrows(CertificateException::class.java) { check(certB, "home-b.local") }
    }

    @Test
    fun rejectedCertificate_isReportedOnce_andNotAfterTrusting() = runBlocking {
        val seen = mutableListOf<ServerCertificateTrust.Untrusted>()
        val collector = launch(Dispatchers.Unconfined) { ServerCertificateTrust.rejections.collect { seen += it } }
        val rejected = ServerCertificateTrust.Untrusted("open-app.local", certA)

        assertThrows(CertificateException::class.java) { check(certA, "open-app.local") }
        assertEquals(listOf(rejected), seen)

        ServerCertificateTrust.remember(rejected)
        check(certA, "open-app.local")
        assertEquals(listOf(rejected), seen)
        collector.cancel()
    }
}
