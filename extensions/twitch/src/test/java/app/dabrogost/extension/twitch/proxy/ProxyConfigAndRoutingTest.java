package app.dabrogost.extension.twitch.proxy;

import org.junit.Test;

import java.net.InetSocketAddress;
import java.net.Proxy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class ProxyConfigAndRoutingTest {

    @Test
    public void parsesValidHttpsProxyUrls() {
        ProxyConfig.ParsedProxy plain =
                ProxyConfig.parseHttpsProxyUrl("https://proxy.example.com");
        assertEquals("proxy.example.com", plain.host);
        assertEquals(443, plain.port);
        assertNull(plain.username);
        assertNull(plain.proxyAuthHeader);
        assertEquals(Proxy.Type.HTTP, plain.javaProxy.type());
        assertEquals(443, ((InetSocketAddress) plain.javaProxy.address()).getPort());

        ProxyConfig.ParsedProxy authPort =
                ProxyConfig.parseHttpsProxyUrl("HTTPS://alice%40mail:s3%2Bcr%40t@Proxy.Example.ORG:8443/");
        assertEquals("proxy.example.org", authPort.host);
        assertEquals(8443, authPort.port);
        assertEquals("alice@mail", authPort.username);
        // "alice@mail:s3+cr@t" -> Base64
        assertEquals("Basic YWxpY2VAbWFpbDpzMytjckB0", authPort.proxyAuthHeader);
        assertEquals("https://alice@mail@proxy.example.org:8443", authPort.maskedDescription());

        ProxyConfig.ParsedProxy ipv4 =
                ProxyConfig.parseHttpsProxyUrl("https://203.0.113.10:3128");
        assertEquals("203.0.113.10", ipv4.host);
        assertEquals(3128, ipv4.port);

        ProxyConfig.ParsedProxy ipv6 =
                ProxyConfig.parseHttpsProxyUrl("https://user:pw@[2001:db8::1]:9443");
        assertEquals("2001:db8::1", ipv6.host);
        assertEquals(9443, ipv6.port);
        assertNotNull(ipv6.proxyAuthHeader);
    }

    @Test
    public void rejectsNonHttpsAndMalformedProxyUrls() {
        String[] invalid = {
                "",
                "   ",
                "http://proxy.example.com:8080",
                "socks5://proxy.example.com:1080",
                "proxy.example.com:443",
                "https://proxy.example.com:0",
                "https://proxy.example.com:65536",
                "https://proxy.example.com/path",
                "https://[2001:db8::1",
                "https://user@",
                "https://"
        };
        for (String url : invalid) {
            try {
                ProxyConfig.parseHttpsProxyUrl(url);
                fail("Expected IllegalArgumentException for: " + url);
            } catch (IllegalArgumentException expected) {
                // expected
            }
        }
    }

    @Test
    public void buildsUrlFromSeparateFieldsWithSpecialCharacterCredentials() {
        String url = ProxyConfig.buildHttpsProxyUrl("proxy.example.com", "8443", "us@er", "p@ss:w/rd%1");
        ProxyConfig.ParsedProxy parsed = ProxyConfig.parseHttpsProxyUrl(url);
        assertEquals("proxy.example.com", parsed.host);
        assertEquals(8443, parsed.port);
        assertEquals("us@er", parsed.username);
        assertEquals("p@ss:w/rd%1", parsed.password);
        assertEquals(
                "Basic " + java.util.Base64.getEncoder().encodeToString(
                        "us@er:p@ss:w/rd%1".getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                parsed.proxyAuthHeader);

        assertEquals("https://proxy.example.com:443", ProxyConfig.buildHttpsProxyUrl("proxy.example.com", "", "", ""));
        assertEquals("", ProxyConfig.buildHttpsProxyUrl("  ", "443", "u", "p"));
    }

    @Test
    public void pastedFullUrlKeepsOrOverridesCredentialsAndPort() {
        String kept = ProxyConfig.buildHttpsProxyUrl("https://alice:secret@proxy.example.com:9443", "", "", "");
        ProxyConfig.ParsedProxy keptParsed = ProxyConfig.parseHttpsProxyUrl(kept);
        assertEquals(9443, keptParsed.port);
        assertEquals("alice", keptParsed.username);
        assertEquals("secret", keptParsed.password);

        String overridden = ProxyConfig.buildHttpsProxyUrl(
                "https://alice:secret@proxy.example.com:9443", "3128", "bob", "hunter2");
        ProxyConfig.ParsedProxy overParsed = ProxyConfig.parseHttpsProxyUrl(overridden);
        assertEquals(3128, overParsed.port);
        assertEquals("bob", overParsed.username);
        assertEquals("hunter2", overParsed.password);
    }

    @Test
    public void splitTunnelMatchesOnlyControlPlaneAndManifestHosts() {
        assertTrue(SplitTunnelProxySelector.shouldProxyHost("gql.twitch.tv"));
        assertTrue(SplitTunnelProxySelector.shouldProxyHost("GQL.TWITCH.TV."));
        assertTrue(SplitTunnelProxySelector.shouldProxyHost("usher.ttvnw.net"));
        assertTrue(SplitTunnelProxySelector.shouldProxyHost("euc11.playlist.ttvnw.net"));
        assertTrue(SplitTunnelProxySelector.shouldProxyHost("video-weaver.iad05.hls.ttvnw.net"));
        assertTrue(SplitTunnelProxySelector.shouldProxyHost("abc123.playlist.live-video.net"));

        assertFalse(SplitTunnelProxySelector.shouldProxyHost("video-edge-c2c408.iad05.abs.hls.ttvnw.net"));
        assertFalse(SplitTunnelProxySelector.shouldProxyHost("d2nvs31859zcd8.j.cloudfront.hls.ttvnw.net"));
        assertFalse(SplitTunnelProxySelector.shouldProxyHost("d111111abcdef8.cloudfront.net"));
        assertFalse(SplitTunnelProxySelector.shouldProxyHost("www.twitch.tv"));
        assertFalse(SplitTunnelProxySelector.shouldProxyHost("passport.twitch.tv"));
        assertFalse(SplitTunnelProxySelector.shouldProxyHost("static.twitchcdn.net"));
        assertFalse(SplitTunnelProxySelector.shouldProxyHost("static-cdn.jtvnw.net"));
        assertFalse(SplitTunnelProxySelector.shouldProxyHost("edge.rufio.hls.live-video.net"));
        assertFalse(SplitTunnelProxySelector.shouldProxyHost(null));
        assertFalse(SplitTunnelProxySelector.shouldProxyHost(""));
    }
}
