package app.dabrogost.extension.twitch.proxy;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.net.URI;
import java.util.Locale;

/**
 * Pure JSON classifier, batch splitter, and response splicer for Twitch Android GraphQL requests.
 */
public final class GqlPlaybackProcessor {
    public static final String MARKER_STRIP_AUTH = "X-Morphe-Strip-Auth";

    private GqlPlaybackProcessor() {
    }

    public enum OpKind {
        PURE_PLAYBACK,
        HYBRID_THEATRE_PRELOAD,
        HYBRID_FEED_VAR,
        NORMAL
    }

    public enum PlanMode {
        PASS_THROUGH,
        STRIP_AUTH_ONLY,
        REWRITE_AUTH_ONLY,
        DUAL_FETCH_SINGLE_THEATRE,
        SPLIT_BATCH
    }

    public static final class Plan {
        public final PlanMode mode;
        public final byte[] rewrittenAuthBody;
        public final byte[] anonBatchBody;
        public final int totalBatchSize;
        public final int[] authOrigIndices;
        public final int[] anonOrigIndices;
        public final boolean[] anonIsTheatreCompanion;

        Plan(
                PlanMode mode,
                byte[] rewrittenAuthBody,
                byte[] anonBatchBody,
                int totalBatchSize,
                int[] authOrigIndices,
                int[] anonOrigIndices,
                boolean[] anonIsTheatreCompanion
        ) {
            this.mode = mode;
            this.rewrittenAuthBody = rewrittenAuthBody;
            this.anonBatchBody = anonBatchBody;
            this.totalBatchSize = totalBatchSize;
            this.authOrigIndices = authOrigIndices;
            this.anonOrigIndices = anonOrigIndices;
            this.anonIsTheatreCompanion = anonIsTheatreCompanion;
        }

        static Plan passThrough() {
            return new Plan(PlanMode.PASS_THROUGH, null, null, 0, null, null, null);
        }

        static Plan stripAuthOnly() {
            return new Plan(PlanMode.STRIP_AUTH_ONLY, null, null, 0, null, null, null);
        }

        static Plan dualFetchSingleTheatre() {
            return new Plan(PlanMode.DUAL_FETCH_SINGLE_THEATRE, null, null, 0, null, null, null);
        }
    }

    public static boolean isTargetGqlRequest(String method, String urlString) {
        if (!"POST".equalsIgnoreCase(method) || urlString == null) {
            return false;
        }
        try {
            URI uri = URI.create(urlString);
            String host = uri.getHost();
            if (host == null) {
                return false;
            }
            String lowerHost = host.toLowerCase(Locale.ROOT);
            if (!"gql.twitch.tv".equals(lowerHost)
                    && !"gql-1up7d8v0zlno210x.twitch.tv".equals(lowerHost)) {
                return false;
            }
            String path = uri.getPath();
            return "/gql".equals(path) || "/gql/".equals(path);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public static OpKind classifyOperation(JSONObject op) {
        if (op == null) {
            return OpKind.NORMAL;
        }
        String opName = op.optString("operationName", "");
        String query = op.optString("query", "");

        if (opName.endsWith("Mutation") || query.trim().startsWith("mutation")) {
            return OpKind.NORMAL;
        }

        if ("TheatrePortalPreloadQuery".equals(opName)
                || opName.contains("TheatrePortalPreload")) {
            return OpKind.HYBRID_THEATRE_PRELOAD;
        }

        JSONObject variables = op.optJSONObject("variables");
        if (variables != null && (variables.optBoolean("includePlaybackAccessToken", false)
                || variables.optBoolean("withPreviewToken", false))) {
            return OpKind.HYBRID_FEED_VAR;
        }

        if (opName.contains("PlaybackAccessToken")
                || "StreamAccessTokenQuery".equals(opName)
                || "VodAccessTokenQuery".equals(opName)) {
            return OpKind.PURE_PLAYBACK;
        }

        if (!query.isEmpty()
                && (query.contains("streamPlaybackAccessToken")
                        || query.contains("videoPlaybackAccessToken"))
                && !query.contains("ClipModelFragment")
                && !query.contains("recentChatMessages")) {
            return OpKind.PURE_PLAYBACK;
        }

        return OpKind.NORMAL;
    }

    public static Plan analyzeRequestBody(String jsonText) {
        if (jsonText == null) {
            return Plan.passThrough();
        }
        String trimmed = jsonText.trim();
        if (trimmed.isEmpty()) {
            return Plan.passThrough();
        }

        try {
            Object parsed = new JSONTokener(trimmed).nextValue();
            if (parsed instanceof JSONObject) {
                return analyzeSingleOp((JSONObject) parsed);
            }
            if (parsed instanceof JSONArray) {
                return analyzeBatchOps((JSONArray) parsed);
            }
        } catch (JSONException ignored) {
            return Plan.passThrough();
        }
        return Plan.passThrough();
    }

    private static Plan analyzeSingleOp(JSONObject op) throws JSONException {
        switch (classifyOperation(op)) {
            case PURE_PLAYBACK:
                return Plan.stripAuthOnly();
            case HYBRID_THEATRE_PRELOAD:
                return Plan.dualFetchSingleTheatre();
            case HYBRID_FEED_VAR:
                JSONObject sanitized = sanitizeFeedVarsCopy(op);
                return new Plan(
                        PlanMode.REWRITE_AUTH_ONLY,
                        sanitized.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                        null,
                        0,
                        null,
                        null,
                        null
                );
            case NORMAL:
            default:
                return Plan.passThrough();
        }
    }

    private static Plan analyzeBatchOps(JSONArray batch) throws JSONException {
        int n = batch.length();
        if (n == 0) {
            return Plan.passThrough();
        }

        OpKind[] kinds = new OpKind[n];
        int pureCount = 0;
        int theatreCount = 0;
        int feedVarCount = 0;

        for (int i = 0; i < n; i++) {
            JSONObject obj = batch.optJSONObject(i);
            OpKind kind = classifyOperation(obj);
            kinds[i] = kind;
            if (kind == OpKind.PURE_PLAYBACK) {
                pureCount++;
            } else if (kind == OpKind.HYBRID_THEATRE_PRELOAD) {
                theatreCount++;
            } else if (kind == OpKind.HYBRID_FEED_VAR) {
                feedVarCount++;
            }
        }

        if (pureCount == 0 && theatreCount == 0 && feedVarCount == 0) {
            return Plan.passThrough();
        }
        if (pureCount == n) {
            return Plan.stripAuthOnly();
        }
        if (pureCount == 0 && theatreCount == 0) {
            JSONArray rewritten = new JSONArray();
            for (int i = 0; i < n; i++) {
                JSONObject obj = batch.optJSONObject(i);
                rewritten.put(kinds[i] == OpKind.HYBRID_FEED_VAR ? sanitizeFeedVarsCopy(obj) : obj);
            }
            return new Plan(
                    PlanMode.REWRITE_AUTH_ONLY,
                    rewritten.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    null,
                    n,
                    null,
                    null,
                    null
            );
        }

        JSONArray authBatch = new JSONArray();
        JSONArray anonBatch = new JSONArray();
        int[] authOrig = new int[n];
        int[] anonOrig = new int[pureCount + theatreCount];
        boolean[] anonIsTheatre = new boolean[pureCount + theatreCount];
        int authIdx = 0;
        int anonIdx = 0;

        for (int i = 0; i < n; i++) {
            JSONObject obj = batch.optJSONObject(i);
            OpKind kind = kinds[i];
            if (kind == OpKind.PURE_PLAYBACK) {
                anonBatch.put(obj);
                anonOrig[anonIdx] = i;
                anonIsTheatre[anonIdx] = false;
                anonIdx++;
            } else if (kind == OpKind.HYBRID_THEATRE_PRELOAD) {
                authBatch.put(obj);
                authOrig[authIdx++] = i;

                anonBatch.put(obj);
                anonOrig[anonIdx] = i;
                anonIsTheatre[anonIdx] = true;
                anonIdx++;
            } else if (kind == OpKind.HYBRID_FEED_VAR) {
                authBatch.put(sanitizeFeedVarsCopy(obj));
                authOrig[authIdx++] = i;
            } else {
                authBatch.put(obj != null ? obj : batch.get(i));
                authOrig[authIdx++] = i;
            }
        }

        int[] finalAuthOrig = new int[authIdx];
        System.arraycopy(authOrig, 0, finalAuthOrig, 0, authIdx);

        return new Plan(
                PlanMode.SPLIT_BATCH,
                authBatch.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                anonBatch.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                n,
                finalAuthOrig,
                anonOrig,
                anonIsTheatre
        );
    }

    private static JSONObject sanitizeFeedVarsCopy(JSONObject op) throws JSONException {
        JSONObject copy = new JSONObject(op.toString());
        JSONObject vars = copy.optJSONObject("variables");
        if (vars != null) {
            if (vars.has("includePlaybackAccessToken")) {
                vars.put("includePlaybackAccessToken", false);
            }
            if (vars.has("withPreviewToken")) {
                vars.put("withPreviewToken", false);
            }
        }
        return copy;
    }

    /**
     * Splices anonymous {@code streamPlaybackAccessToken} / {@code videoPlaybackAccessToken} from
     * {@code anonRespJson} into {@code authRespJson} while keeping authenticated {@code user.self}
     * and chat data intact. Returns {@code null} on malformed inputs so caller can fail open.
     */
    public static String spliceTheatrePreloadResponse(String authRespJson, String anonRespJson) {
        if (authRespJson == null || anonRespJson == null) {
            return null;
        }
        try {
            Object authParsed = new JSONTokener(authRespJson).nextValue();
            Object anonParsed = new JSONTokener(anonRespJson).nextValue();
            if (!(authParsed instanceof JSONObject) || !(anonParsed instanceof JSONObject)) {
                return null;
            }
            JSONObject authObj = (JSONObject) authParsed;
            JSONObject anonObj = (JSONObject) anonParsed;
            spliceTheatreObjects(authObj, anonObj);
            return authObj.toString();
        } catch (JSONException e) {
            return null;
        }
    }

    private static boolean spliceTheatreObjects(JSONObject authObj, JSONObject anonObj)
            throws JSONException {
        if (authObj == null || anonObj == null) {
            return false;
        }
        JSONObject authData = authObj.optJSONObject("data");
        JSONObject anonData = anonObj.optJSONObject("data");
        if (authData == null || anonData == null) {
            return false;
        }
        boolean spliced = false;
        for (String field : new String[]{"streamPlaybackAccessToken", "videoPlaybackAccessToken"}) {
            JSONObject anonToken = anonData.optJSONObject(field);
            if (anonToken != null
                    && !anonToken.optString("value", "").isEmpty()
                    && !anonToken.optString("signature", "").isEmpty()) {
                authData.put(field, anonToken);
                spliced = true;
            }
        }
        return spliced;
    }

    /**
     * Merges split batch response arrays back into the original batch order.
     * Returns {@code null} if either response cannot be aligned safely.
     */
    public static String mergeBatchResponses(
            String authRespJson,
            String anonRespJson,
            Plan plan
    ) {
        if (authRespJson == null || anonRespJson == null || plan == null
                || plan.mode != PlanMode.SPLIT_BATCH) {
            return null;
        }
        try {
            Object authParsed = new JSONTokener(authRespJson).nextValue();
            Object anonParsed = new JSONTokener(anonRespJson).nextValue();
            if (!(authParsed instanceof JSONArray) || !(anonParsed instanceof JSONArray)) {
                return null;
            }
            JSONArray authArr = (JSONArray) authParsed;
            JSONArray anonArr = (JSONArray) anonParsed;
            if (authArr.length() != plan.authOrigIndices.length
                    || anonArr.length() != plan.anonOrigIndices.length) {
                return null;
            }

            Object[] merged = new Object[plan.totalBatchSize];
            for (int i = 0; i < plan.authOrigIndices.length; i++) {
                merged[plan.authOrigIndices[i]] = authArr.get(i);
            }
            for (int i = 0; i < plan.anonOrigIndices.length; i++) {
                int origIdx = plan.anonOrigIndices[i];
                if (plan.anonIsTheatreCompanion[i]) {
                    Object authItem = merged[origIdx];
                    if (authItem instanceof JSONObject && anonArr.opt(i) instanceof JSONObject) {
                        spliceTheatreObjects((JSONObject) authItem, anonArr.getJSONObject(i));
                    }
                } else {
                    merged[origIdx] = anonArr.get(i);
                }
            }

            JSONArray result = new JSONArray();
            for (int i = 0; i < merged.length; i++) {
                result.put(merged[i] != null ? merged[i] : JSONObject.NULL);
            }
            return result.toString();
        } catch (JSONException e) {
            return null;
        }
    }
}
