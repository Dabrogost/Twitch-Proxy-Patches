package app.dabrogost.extension.twitch.gql;

import java.io.IOException;

/**
 * Lightweight, reflection-free bridge between {@link MorpheGqlFilterInterceptor} and Twitch's
 * obfuscated OkHttp 4.12.0 classes. Completely decoupled from the HTTPS proxy patch.
 */
public final class MorpheGqlFilterBridge {
    private MorpheGqlFilterBridge() {
    }

    public static Object chainRequest(Object chain) {
        return rawChainRequest(chain);
    }

    public static Object chainProceed(Object chain, Object request) throws IOException {
        return rawChainProceed(chain, request);
    }

    public static String getRequestUrl(Object request) {
        return rawGetRequestUrl(request);
    }

    public static String getRequestMethod(Object request) {
        return rawGetRequestMethod(request);
    }

    public static byte[] readRequestBodyBytes(Object request) throws IOException {
        Object body = rawGetRequestBody(request);
        if (body == null) {
            return null;
        }
        return rawReadRequestBodyBytes(body);
    }

    public static Object rebuildRequestWithoutAcceptEncoding(Object request) {
        Object builder = rawNewRequestBuilder(request);
        Object headersBuilder = rawGetRequestBuilderHeaders(builder);
        rawRemoveHeader(headersBuilder, "Accept-Encoding");
        return rawBuildRequest(builder);
    }

    public static int getResponseCode(Object response) {
        return rawGetResponseCode(response);
    }

    public static String getResponseHeader(Object response, String name) {
        return rawGetResponseHeader(response, name);
    }

    public static byte[] readResponseBodyBytes(Object response) throws IOException {
        Object body = rawGetResponseBody(response);
        return body == null ? null : rawReadResponseBodyBytes(body);
    }

    public static Object getResponseBodyContentType(Object response) {
        Object body = rawGetResponseBody(response);
        return body == null ? null : rawGetResponseBodyContentType(body);
    }

    public static Object rebuildResponseWithBody(Object response, byte[] newBytes, Object contentType) {
        Object builder = rawNewResponseBuilder(response);
        Object headersBuilder = rawGetResponseBuilderHeaders(builder);
        rawRemoveHeader(headersBuilder, "Content-Encoding");
        rawRemoveHeader(headersBuilder, "Content-Length");
        Object newBody = rawCreateResponseBody(newBytes, contentType);
        rawSetResponseBuilderBody(builder, newBody);
        return rawBuildResponse(builder);
    }

    public static Object buildEmpty204Response(Object request) {
        Object emptyBody = rawCreateResponseBody(new byte[0], null);
        return rawBuildEmpty204Response(request, emptyBody);
    }

    // -------------------------------------------------------------------------
    // Patch-time bytecode-replaced primitives
    // -------------------------------------------------------------------------

    private static Object rawChainRequest(Object chain) {
        throw new UnsupportedOperationException("Not patched");
    }

    private static Object rawChainProceed(Object chain, Object request) throws IOException {
        throw new UnsupportedOperationException("Not patched");
    }

    private static String rawGetRequestUrl(Object request) {
        throw new UnsupportedOperationException("Not patched");
    }

    private static String rawGetRequestMethod(Object request) {
        throw new UnsupportedOperationException("Not patched");
    }

    private static Object rawGetRequestBody(Object request) {
        throw new UnsupportedOperationException("Not patched");
    }

    private static byte[] rawReadRequestBodyBytes(Object requestBody) throws IOException {
        throw new UnsupportedOperationException("Not patched");
    }

    private static Object rawNewRequestBuilder(Object request) {
        throw new UnsupportedOperationException("Not patched");
    }

    private static Object rawGetRequestBuilderHeaders(Object requestBuilder) {
        throw new UnsupportedOperationException("Not patched");
    }

    private static void rawRemoveHeader(Object headersBuilder, String name) {
        throw new UnsupportedOperationException("Not patched");
    }

    private static Object rawBuildRequest(Object requestBuilder) {
        throw new UnsupportedOperationException("Not patched");
    }

    private static int rawGetResponseCode(Object response) {
        throw new UnsupportedOperationException("Not patched");
    }

    private static String rawGetResponseHeader(Object response, String name) {
        throw new UnsupportedOperationException("Not patched");
    }

    private static Object rawGetResponseBody(Object response) {
        throw new UnsupportedOperationException("Not patched");
    }

    private static byte[] rawReadResponseBodyBytes(Object responseBody) throws IOException {
        throw new UnsupportedOperationException("Not patched");
    }

    private static Object rawGetResponseBodyContentType(Object responseBody) {
        throw new UnsupportedOperationException("Not patched");
    }

    private static Object rawCreateResponseBody(byte[] bytes, Object mediaType) {
        throw new UnsupportedOperationException("Not patched");
    }

    private static Object rawNewResponseBuilder(Object response) {
        throw new UnsupportedOperationException("Not patched");
    }

    private static Object rawGetResponseBuilderHeaders(Object responseBuilder) {
        throw new UnsupportedOperationException("Not patched");
    }

    private static void rawSetResponseBuilderBody(Object responseBuilder, Object responseBody) {
        throw new UnsupportedOperationException("Not patched");
    }

    private static Object rawBuildResponse(Object responseBuilder) {
        throw new UnsupportedOperationException("Not patched");
    }

    private static Object rawBuildEmpty204Response(Object request, Object emptyBody) {
        throw new UnsupportedOperationException("Not patched");
    }
}
