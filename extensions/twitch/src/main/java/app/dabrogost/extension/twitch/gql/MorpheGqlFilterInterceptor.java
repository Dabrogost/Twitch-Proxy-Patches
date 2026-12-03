package app.dabrogost.extension.twitch.gql;

import android.util.Log;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;

/**
 * Application-level OkHttp interceptor that filters targeted Twitch GraphQL responses
 * (Stories, Continue Watching, Offline Channels, Turbo Following Upsell, Promo Banners,
 * Leaderboards, and Stream Extensions) for React Native and Native clients.
 */
public final class MorpheGqlFilterInterceptor {
    public static final MorpheGqlFilterInterceptor INSTANCE = new MorpheGqlFilterInterceptor();

    private MorpheGqlFilterInterceptor() {
    }

    public Object interceptImpl(Object chain) throws IOException {
        Object originalRequest = MorpheGqlFilterBridge.chainRequest(chain);
        if (!GqlFeedFilterConfig.isAnyFilterEnabled()) {
            return MorpheGqlFilterBridge.chainProceed(chain, originalRequest);
        }

        if (GqlFeedFilterConfig.isHideBannersEnabled()) {
            try {
                String url = MorpheGqlFilterBridge.getRequestUrl(originalRequest);
                if (GqlFeedFilter.isBannerAdRequest(url)) {
                    return MorpheGqlFilterBridge.buildEmpty204Response(originalRequest);
                }
            } catch (Throwable t) {
                Log.w(GqlFeedFilterConfig.TAG, "Failed blocking banner ad request; failing open", t);
            }
        }

        String requestJson = null;
        try {
            String method = MorpheGqlFilterBridge.getRequestMethod(originalRequest);
            String url = MorpheGqlFilterBridge.getRequestUrl(originalRequest);
            if (GqlFeedFilter.isTargetGqlRequest(method, url)) {
                byte[] reqBytes = MorpheGqlFilterBridge.readRequestBodyBytes(originalRequest);
                if (reqBytes != null && reqBytes.length > 0) {
                    String candidate = new String(reqBytes, StandardCharsets.UTF_8);
                    if (GqlFeedFilter.shouldInspectRequest(candidate)) {
                        requestJson = candidate;
                    }
                }
            }
        } catch (Throwable t) {
            Log.w(GqlFeedFilterConfig.TAG, "Failed checking GQL filter request; failing open", t);
            requestJson = null;
        }

        if (requestJson == null) {
            return MorpheGqlFilterBridge.chainProceed(chain, originalRequest);
        }

        Object requestToSend;
        try {
            requestToSend = MorpheGqlFilterBridge.rebuildRequestWithoutAcceptEncoding(originalRequest);
        } catch (Throwable t) {
            requestToSend = originalRequest;
        }

        Object response = MorpheGqlFilterBridge.chainProceed(chain, requestToSend);
        Object contentType = null;
        byte[] respBytes = null;
        try {
            int code = MorpheGqlFilterBridge.getResponseCode(response);
            if (code < 200 || code >= 300) {
                return response;
            }
            contentType = MorpheGqlFilterBridge.getResponseBodyContentType(response);
            respBytes = readDecompressedBodyBytes(response);
            if (respBytes == null) {
                return response;
            }
            byte[] outBytes = respBytes;
            if (respBytes.length > 0) {
                String respText = new String(respBytes, StandardCharsets.UTF_8);
                String filtered = GqlFeedFilter.filterResponseJson(requestJson, respText);
                if (filtered != null) {
                    outBytes = filtered.getBytes(StandardCharsets.UTF_8);
                }
            }
            return MorpheGqlFilterBridge.rebuildResponseWithBody(response, outBytes, contentType);
        } catch (Throwable t) {
            Log.w(GqlFeedFilterConfig.TAG, "Failed filtering GQL response; failing open", t);
            if (respBytes != null) {
                try {
                    return MorpheGqlFilterBridge.rebuildResponseWithBody(response, respBytes, contentType);
                } catch (Throwable ignored) {
                }
            }
            return response;
        }
    }

    private static byte[] readDecompressedBodyBytes(Object response) throws IOException {
        byte[] raw = MorpheGqlFilterBridge.readResponseBodyBytes(response);
        if (raw == null || raw.length == 0) {
            return raw;
        }
        String encoding = MorpheGqlFilterBridge.getResponseHeader(response, "Content-Encoding");
        boolean isGzip = "gzip".equalsIgnoreCase(encoding)
                || (raw.length >= 2 && raw[0] == (byte) 0x1F && raw[1] == (byte) 0x8B);
        if (!isGzip) {
            return raw;
        }
        try (GZIPInputStream gis = new GZIPInputStream(new ByteArrayInputStream(raw));
             ByteArrayOutputStream out = new ByteArrayOutputStream(raw.length * 2)) {
            byte[] buf = new byte[4096];
            int read;
            while ((read = gis.read(buf)) != -1) {
                out.write(buf, 0, read);
            }
            return out.toByteArray();
        }
    }
}
