package app.dabrogost.extension.twitch.proxy;

import org.junit.Test;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class ProxyConfigAndRoutingTest {

    @Test
    public void parsesValidMultiProtocolProxyUrls() {
        ProxyConfig.ParsedProxy httpsPlain =
                ProxyConfig.parseProxyUrl("https://proxy.example.com");
        assertEquals(ProxyConfig.ProxyProtocol.HTTPS, httpsPlain.protocol);
        assertEquals("proxy.example.com", httpsPlain.host);
        assertEquals(443, httpsPlain.port);
        assertNull(httpsPlain.username);
        assertNull(httpsPlain.proxyAuthHeader);
        assertEquals(Proxy.Type.HTTP, httpsPlain.javaProxy.type());
        assertEquals(443, ((InetSocketAddress) httpsPlain.javaProxy.address()).getPort());

        ProxyConfig.ParsedProxy httpsAuthPort =
                ProxyConfig.parseProxyUrl("HTTPS://alice%40mail:s3%2Bcr%40t@Proxy.Example.ORG:8443/");
        assertEquals(ProxyConfig.ProxyProtocol.HTTPS, httpsAuthPort.protocol);
        assertEquals("proxy.example.org", httpsAuthPort.host);
        assertEquals(8443, httpsAuthPort.port);
        assertEquals("alice@mail", httpsAuthPort.username);
        assertEquals("Basic YWxpY2VAbWFpbDpzMytjckB0", httpsAuthPort.proxyAuthHeader);
        assertEquals("https://alice@mail@proxy.example.org:8443", httpsAuthPort.maskedDescription());

        ProxyConfig.ParsedProxy httpDefault =
                ProxyConfig.parseProxyUrl("http://user:pass@203.0.113.10");
        assertEquals(ProxyConfig.ProxyProtocol.HTTP, httpDefault.protocol);
        assertEquals("203.0.113.10", httpDefault.host);
        assertEquals(8080, httpDefault.port);
        assertEquals(Proxy.Type.HTTP, httpDefault.javaProxy.type());
        assertEquals("Basic dXNlcjpwYXNz", httpDefault.proxyAuthHeader);
        assertEquals("http://user@203.0.113.10:8080", httpDefault.maskedDescription());

        ProxyConfig.ParsedProxy socks5 =
                ProxyConfig.parseProxyUrl("socks5://bob:secret@socks.example.com");
        assertEquals(ProxyConfig.ProxyProtocol.SOCKS5, socks5.protocol);
        assertEquals("socks.example.com", socks5.host);
        assertEquals(1080, socks5.port);
        assertEquals("bob", socks5.username);
        assertEquals("secret", socks5.password);
        assertNull(socks5.proxyAuthHeader);
        assertEquals(Proxy.Type.SOCKS, socks5.javaProxy.type());
        assertEquals("socks5://bob@socks.example.com:1080", socks5.maskedDescription());

        ProxyConfig.ParsedProxy socks5h =
                ProxyConfig.parseProxyUrl("SOCKS5H://user:pw@[2001:db8::1]:9050");
        assertEquals(ProxyConfig.ProxyProtocol.SOCKS5H, socks5h.protocol);
        assertEquals("2001:db8::1", socks5h.host);
        assertEquals(9050, socks5h.port);
        assertEquals(Proxy.Type.SOCKS, socks5h.javaProxy.type());
        assertEquals("socks5h://user@[2001:db8::1]:9050", socks5h.maskedDescription());

        ProxyConfig.ParsedProxy socks4a =
                ProxyConfig.parseProxyUrl("socks4a://myuser@proxy.example.com:1081");
        assertEquals(ProxyConfig.ProxyProtocol.SOCKS4A, socks4a.protocol);
        assertEquals("myuser", socks4a.username);
        assertNull(socks4a.password);
        assertEquals(1081, socks4a.port);
        assertEquals(Proxy.Type.SOCKS, socks4a.javaProxy.type());

        ProxyConfig.ParsedProxy socks4 =
                ProxyConfig.parseProxyUrl("socks4://198.51.100.7");
        assertEquals(ProxyConfig.ProxyProtocol.SOCKS4, socks4.protocol);
        assertEquals(1080, socks4.port);
        assertEquals(Proxy.Type.SOCKS, socks4.javaProxy.type());
    }

    @Test
    public void rejectsUnsupportedAndMalformedProxyUrls() {
        String[] invalid = {
                "",
                "   ",
                "ftp://proxy.example.com:21",
                "ws://proxy.example.com:80",
                "proxy.example.com:443",
                "https://proxy.example.com:0",
                "https://proxy.example.com:65536",
                "https://proxy.example.com/path",
                "https://[2001:db8::1",
                "https://user@",
                "https://",
                "socks4://user:password@proxy.example.com:1080",
                "socks4a://user:password@proxy.example.com:1080",
                "socks4a://user%00bad@proxy.example.com:1080",
                "socks5://" + repeat('a', 256) + ":pw@proxy.example.com:1080",
                "socks5://user:" + repeat('p', 256) + "@proxy.example.com:1080"
        };
        for (String url : invalid) {
            try {
                ProxyConfig.parseProxyUrl(url);
                fail("Expected IllegalArgumentException for: " + url);
            } catch (IllegalArgumentException expected) {
                // expected
            }
        }
    }

    @Test
    public void decodePercentUtf8HandlesMultibyteCharactersWithoutOverflow() {
        // Previously overflowed byte[value.length()] when raw multibyte UTF-8 chars appeared with %xx.
        String decoded = ProxyConfig.decodePercentUtf8("ééééé%20€😀%40");
        assertEquals("ééééé €😀@", decoded);

        String url = ProxyConfig.buildProxyUrl(
                ProxyConfig.ProxyProtocol.SOCKS5H,
                "proxy.example.com",
                "1080",
                "üser€",
                "päss😀%1"
        );
        ProxyConfig.ParsedProxy parsed = ProxyConfig.parseProxyUrl(url);
        assertEquals("üser€", parsed.username);
        assertEquals("päss😀%1", parsed.password);
    }

    @Test
    public void buildsUrlFromSeparateFieldsAcrossProtocols() {
        String httpsUrl = ProxyConfig.buildProxyUrl(
                ProxyConfig.ProxyProtocol.HTTPS, "proxy.example.com", "8443", "us@er", "p@ss:w/rd%1");
        ProxyConfig.ParsedProxy parsed = ProxyConfig.parseProxyUrl(httpsUrl);
        assertEquals(ProxyConfig.ProxyProtocol.HTTPS, parsed.protocol);
        assertEquals("proxy.example.com", parsed.host);
        assertEquals(8443, parsed.port);
        assertEquals("us@er", parsed.username);
        assertEquals("p@ss:w/rd%1", parsed.password);
        assertEquals(
                "Basic " + Base64.getEncoder().encodeToString(
                        "us@er:p@ss:w/rd%1".getBytes(StandardCharsets.UTF_8)),
                parsed.proxyAuthHeader);

        assertEquals(
                "https://proxy.example.com:443",
                ProxyConfig.buildProxyUrl(ProxyConfig.ProxyProtocol.HTTPS, "proxy.example.com", "", "", "")
        );
        assertEquals(
                "http://proxy.example.com:8080",
                ProxyConfig.buildProxyUrl(ProxyConfig.ProxyProtocol.HTTP, "proxy.example.com", "", "", "")
        );
        assertEquals(
                "socks5h://proxy.example.com:1080",
                ProxyConfig.buildProxyUrl(ProxyConfig.ProxyProtocol.SOCKS5H, "proxy.example.com", "", "", "")
        );
        assertEquals(
                "socks4a://alice@proxy.example.com:1080",
                ProxyConfig.buildProxyUrl(ProxyConfig.ProxyProtocol.SOCKS4A, "proxy.example.com", "", "alice", "")
        );
        assertEquals("", ProxyConfig.buildHttpsProxyUrl("  ", "443", "u", "p"));
    }

    @Test
    public void pastedFullUrlKeepsSchemeAndKeepsOrOverridesCredentialsAndPort() {
        String kept = ProxyConfig.buildProxyUrl(
                ProxyConfig.ProxyProtocol.HTTPS,
                "socks5h://alice:secret@proxy.example.com:9050",
                "",
                "",
                ""
        );
        ProxyConfig.ParsedProxy keptParsed = ProxyConfig.parseProxyUrl(kept);
        assertEquals(ProxyConfig.ProxyProtocol.SOCKS5H, keptParsed.protocol);
        assertEquals(9050, keptParsed.port);
        assertEquals("alice", keptParsed.username);
        assertEquals("secret", keptParsed.password);

        String overridden = ProxyConfig.buildProxyUrl(
                ProxyConfig.ProxyProtocol.HTTPS,
                "http://alice:secret@proxy.example.com:9443",
                "3128",
                "bob",
                "hunter2"
        );
        ProxyConfig.ParsedProxy overParsed = ProxyConfig.parseProxyUrl(overridden);
        assertEquals(ProxyConfig.ProxyProtocol.HTTP, overParsed.protocol);
        assertEquals(3128, overParsed.port);
        assertEquals("bob", overParsed.username);
        assertEquals("hunter2", overParsed.password);
    }

    @Test
    public void matchesActiveProxyByTypeHostAndPort() {
        try {
            ProxyConfig.saveSettings(true, "socks5h://user:pw@proxy.example.com:1080");
            Proxy matchingSocks = new Proxy(
                    Proxy.Type.SOCKS, InetSocketAddress.createUnresolved("PROXY.EXAMPLE.COM", 1080));
            Proxy wrongTypeHttp = new Proxy(
                    Proxy.Type.HTTP, InetSocketAddress.createUnresolved("proxy.example.com", 1080));
            Proxy wrongPort = new Proxy(
                    Proxy.Type.SOCKS, InetSocketAddress.createUnresolved("proxy.example.com", 1081));

            assertNotNull(ProxyConfig.getMatchingActiveProxy(matchingSocks));
            assertNull(ProxyConfig.getMatchingActiveProxy(wrongTypeHttp));
            assertNull(ProxyConfig.getMatchingActiveProxy(wrongPort));

            ProxyConfig.saveSettings(true, "http://proxy.example.com:8080");
            Proxy matchingHttp = new Proxy(
                    Proxy.Type.HTTP, InetSocketAddress.createUnresolved("proxy.example.com", 8080));
            assertNotNull(ProxyConfig.getMatchingActiveProxy(matchingHttp));
            assertNull(ProxyConfig.getMatchingActiveProxy(matchingSocks));
        } finally {
            ProxyConfig.saveSettings(false, "");
        }
    }

    @Test
    public void splitTunnelMatchesOnlyControlPlaneAndManifestHosts() {
        assertTrue(SplitTunnelProxySelector.shouldProxyHost("gql.twitch.tv"));
        assertTrue(SplitTunnelProxySelector.shouldProxyHost("GQL.TWITCH.TV."));
        assertTrue(SplitTunnelProxySelector.shouldProxyHost("usher.ttvnw.net"));
        assertTrue(SplitTunnelProxySelector.shouldProxyHost("eu.usher.ttvnw.net"));
        assertTrue(SplitTunnelProxySelector.shouldProxyHost("euc11.playlist.ttvnw.net"));
        assertTrue(SplitTunnelProxySelector.shouldProxyHost("video-weaver.iad05.hls.ttvnw.net"));
        assertTrue(SplitTunnelProxySelector.shouldProxyHost("video-weaver.fra02.hls.live-video.net"));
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

    private static String repeat(char c, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            sb.append(c);
        }
        return sb.toString();
    }
}
