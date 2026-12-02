package app.dabrogost.extension.twitch.proxy;

import android.util.Log;

import java.io.IOException;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Selective ProxySelector routing only Twitch control-plane and HLS manifest hosts through the
 * configured HTTPS proxy while keeping video CDN segments and static/auth traffic direct.
 */
public final class SplitTunnelProxySelector extends ProxySelector {
    private static final List<Proxy> NO_PROXY_LIST = Collections.singletonList(Proxy.NO_PROXY);

    private final ProxySelector delegate;

    private SplitTunnelProxySelector(ProxySelector delegate) {
        this.delegate = delegate;
    }

    public static ProxySelector wrap(ProxySelector existing) {
        if (existing instanceof SplitTunnelProxySelector) {
            return existing;
        }
        return new SplitTunnelProxySelector(existing);
    }

    /**
     * Returns true iff {@code host} belongs to Twitch's token-minting or playlist manifest hosts.
     */
    public static boolean shouldProxyHost(String host) {
        if (host == null) {
            return false;
        }
        String h = host.trim().toLowerCase(Locale.ROOT);
        while (h.endsWith(".")) {
            h = h.substring(0, h.length() - 1);
        }
        if (h.isEmpty()) {
            return false;
        }

        if ("gql.twitch.tv".equals(h) || "gql-1up7d8v0zlno210x.twitch.tv".equals(h)) {
            return true;
        }
        if ("usher.ttvnw.net".equals(h) || h.endsWith(".usher.ttvnw.net")) {
            return true;
        }
        if (h.endsWith(".playlist.ttvnw.net")) {
            return true;
        }
        if (h.startsWith("video-weaver.")
                && (h.endsWith(".hls.ttvnw.net") || h.endsWith(".hls.live-video.net"))) {
            return true;
        }
        if (h.endsWith(".playlist.live-video.net")) {
            return true;
        }
        return false;
    }

    @Override
    public List<Proxy> select(URI uri) {
        if (uri != null) {
            ProxyConfig.ParsedProxy active = ProxyConfig.getActiveProxy();
            if (active != null && shouldProxyHost(uri.getHost())) {
                return Collections.singletonList(active.javaProxy);
            }
        }
        return selectDelegate(uri);
    }

    private List<Proxy> selectDelegate(URI uri) {
        ProxySelector target = delegate;
        if (target == null) {
            ProxySelector sys = ProxySelector.getDefault();
            if (sys != null && !(sys instanceof SplitTunnelProxySelector)) {
                target = sys;
            }
        }
        if (target != null && uri != null) {
            try {
                List<Proxy> result = target.select(uri);
                if (result != null && !result.isEmpty()) {
                    return result;
                }
            } catch (Throwable t) {
                Log.w(ProxyConfig.TAG, "Delegate ProxySelector failed for " + uri, t);
            }
        }
        return NO_PROXY_LIST;
    }

    @Override
    public void connectFailed(URI uri, SocketAddress sa, IOException ioe) {
        if (uri != null && shouldProxyHost(uri.getHost()) && ProxyConfig.isActive()) {
            Log.w(
                    ProxyConfig.TAG,
                    "Proxy connection failed for " + uri + " via " + sa,
                    ioe
            );
            return;
        }
        if (delegate != null) {
            delegate.connectFailed(uri, sa, ioe);
        }
    }
}
