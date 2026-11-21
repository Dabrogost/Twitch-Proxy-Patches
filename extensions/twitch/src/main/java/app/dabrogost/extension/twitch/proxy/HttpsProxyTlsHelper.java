package app.dabrogost.extension.twitch.proxy;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Locale;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Establishes outer TLS to HTTPS proxies, injects preemptive Basic Proxy-Authorization, and tests
 * full TLS-in-TLS CONNECT tunneling.
 */
public final class HttpsProxyTlsHelper {
    private static final Pattern IPV4_PATTERN = Pattern.compile(
            "^(\\d{1,3}\\.){3}\\d{1,3}$"
    );

    private HttpsProxyTlsHelper() {
    }

    /**
     * Called right after OkHttp connects {@code rawSocket} to the proxy TCP endpoint.
     */
    public static Socket upgradeSocketIfHttpsProxy(Socket rawSocket, Proxy routeProxy)
            throws IOException {
        ProxyConfig.ParsedProxy cfg = ProxyConfig.getMatchingActiveProxy(routeProxy);
        if (cfg == null) {
            return rawSocket;
        }
        SSLSocket outerSsl = wrapWithOuterTls(rawSocket, cfg.host, cfg.port);
        return new TunnelSocketWrapper(outerSsl);
    }

    /**
     * Applies preemptive Proxy-Authorization on OkHttp's CONNECT tunnel Request$Builder when routing
     * through our configured HTTPS proxy with credentials.
     */
    public static void applyProxyAuthToBuilder(Proxy routeProxy, Object requestBuilder) {
        ProxyConfig.ParsedProxy cfg = ProxyConfig.getMatchingActiveProxy(routeProxy);
        if (cfg != null && cfg.proxyAuthHeader != null) {
            OkHttpBridge.setRequestBuilderHeader(
                    requestBuilder,
                    "Proxy-Authorization",
                    cfg.proxyAuthHeader
            );
        }
    }

    static SSLSocket wrapWithOuterTls(Socket rawSocket, String host, int port) throws IOException {
        SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
        SSLSocket ssl = (SSLSocket) factory.createSocket(rawSocket, host, port, true);
        boolean success = false;
        try {
            SSLParameters params = ssl.getSSLParameters();
            params.setEndpointIdentificationAlgorithm("HTTPS");
            if (!isIpLiteral(host)) {
                params.setServerNames(Collections.singletonList(new SNIHostName(host)));
            }
            ssl.setSSLParameters(params);
            ssl.startHandshake();

            SSLSession session = ssl.getSession();
            if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(host, session)) {
                throw new SSLPeerUnverifiedException(
                        "HTTPS proxy hostname verification failed for " + host
                );
            }
            success = true;
            return ssl;
        } finally {
            if (!success) {
                closeQuietly(ssl);
            }
        }
    }

    /**
     * Verifies outer proxy TLS, HTTP CONNECT tunnel auth, and inner TLS to usher.ttvnw.net.
     */
    public static String runSelfTest(String rawProxyUrl) {
        long startNs = System.nanoTime();
        ProxyConfig.ParsedProxy cfg;
        try {
            cfg = ProxyConfig.parseHttpsProxyUrl(rawProxyUrl);
        } catch (IllegalArgumentException e) {
            return "Invalid URL: " + e.getMessage();
        }

        Socket tcp = null;
        TunnelSocketWrapper outerWrapper = null;
        SSLSocket innerSsl = null;
        try {
            tcp = new Socket();
            tcp.connect(new InetSocketAddress(cfg.host, cfg.port), 8000);
            tcp.setSoTimeout(8000);

            SSLSocket outerSsl = wrapWithOuterTls(tcp, cfg.host, cfg.port);
            outerWrapper = new TunnelSocketWrapper(outerSsl);

            StringBuilder req = new StringBuilder();
            req.append("CONNECT usher.ttvnw.net:443 HTTP/1.1\r\n");
            req.append("Host: usher.ttvnw.net:443\r\n");
            req.append("Proxy-Connection: Keep-Alive\r\n");
            req.append("User-Agent: okhttp/4.12.0\r\n");
            if (cfg.proxyAuthHeader != null) {
                req.append("Proxy-Authorization: ").append(cfg.proxyAuthHeader).append("\r\n");
            }
            req.append("\r\n");

            OutputStream out = outerWrapper.getOutputStream();
            out.write(req.toString().getBytes(StandardCharsets.US_ASCII));
            out.flush();

            BufferedInputStream in = new BufferedInputStream(outerWrapper.getInputStream());
            String statusLine = readAsciiLine(in);
            if (statusLine == null) {
                return "Proxy closed connection before responding to CONNECT";
            }
            String line;
            while ((line = readAsciiLine(in)) != null && !line.isEmpty()) {
                // Drain tunnel response headers completely before starting inner TLS handshake.
            }

            int statusCode = parseHttpStatusCode(statusLine);
            if (statusCode == 407) {
                return "Auth failed (HTTP 407 Proxy Authentication Required)";
            }
            if (statusCode < 200 || statusCode >= 300) {
                return "CONNECT failed: " + statusLine;
            }

            innerSsl = wrapWithOuterTls(outerWrapper, "usher.ttvnw.net", 443);
            long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
            return "OK: Outer TLS + CONNECT " + statusCode
                    + " + Inner TLS to usher.ttvnw.net (" + elapsedMs + " ms)";
        } catch (Exception e) {
            String msg = e.getMessage();
            return "Test failed: " + e.getClass().getSimpleName()
                    + (msg != null && !msg.isEmpty() ? ": " + msg : "");
        } finally {
            closeQuietly(innerSsl);
            closeQuietly(outerWrapper);
            closeQuietly(tcp);
        }
    }

    private static String readAsciiLine(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder(64);
        int prev = -1;
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') {
                if (prev == '\r' && sb.length() > 0) {
                    sb.setLength(sb.length() - 1);
                }
                return sb.toString();
            }
            sb.append((char) b);
            prev = b;
            if (sb.length() > 8192) {
                throw new IOException("Header line too long");
            }
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    private static int parseHttpStatusCode(String statusLine) {
        String[] parts = statusLine.trim().split("\\s+");
        if (parts.length < 2) {
            return -1;
        }
        try {
            return Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    static boolean isIpLiteral(String host) {
        if (host == null) {
            return false;
        }
        if (host.indexOf(':') >= 0) {
            return true;
        }
        return IPV4_PATTERN.matcher(host).matches();
    }

    private static void closeQuietly(Socket socket) {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }
}
