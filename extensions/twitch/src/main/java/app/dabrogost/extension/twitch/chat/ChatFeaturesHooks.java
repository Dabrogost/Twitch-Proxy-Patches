package app.dabrogost.extension.twitch.chat;

import android.util.Log;
import android.view.View;

/**
 * Fail-open runtime hooks invoked from Twitch's WebSocket listener, OkHttp GQL interceptor, and
 * React Native {@code BaseViewManager.setTestId}.
 */
public final class ChatFeaturesHooks {
    private ChatFeaturesHooks() {
    }

    /**
     * Processes an incoming IRC WebSocket text frame. Records viewer identity and recent messages,
     * and suppresses {@code CLEARMSG}/{@code CLEARCHAT} lines when "Show deleted messages" is active.
     *
     * @return {@code null} if the entire frame was suppressed, otherwise the remaining text.
     */
    public static String processWebSocketMessage(String text) {
        if (text == null || text.isEmpty() || !ChatFeaturesConfig.isAnyChatFeaturePatchEnabled()) {
            return text;
        }
        try {
            return ChatFeaturesStore.processIrcWebSocketFrame(
                    text, ChatFeaturesConfig.Snapshot.live());
        } catch (Throwable t) {
            Log.w(ChatFeaturesConfig.TAG, "Failed processing chat WebSocket frame; failing open", t);
            return text;
        }
    }

    public static boolean shouldInspectGqlRequest(String requestJson) {
        if (requestJson == null || requestJson.isEmpty()
                || !ChatFeaturesConfig.isEffectiveMentionHighlightEnabled()) {
            return false;
        }
        // Only inspect when viewer identity is not yet known so we incur zero steady-state overhead.
        if (ChatFeaturesStore.getCurrentUserLogin() != null) {
            return false;
        }
        return requestJson.contains("ChatUISettings")
                || requestJson.contains("UserEmotes")
                || requestJson.contains("CurrentUser")
                || requestJson.contains("ChatEmoteSets");
    }

    public static void observeGqlResponse(String responseJson) {
        if (responseJson == null || responseJson.isEmpty()
                || !ChatFeaturesConfig.isEffectiveMentionHighlightEnabled()) {
            return;
        }
        try {
            ChatFeaturesStore.observeGqlResponse(responseJson);
        } catch (Throwable t) {
            Log.w(ChatFeaturesConfig.TAG, "Failed observing GQL response for viewer identity", t);
        }
    }

    public static void onRnViewTestId(View view, String testId) {
        if (view == null || !ChatFeaturesConfig.isAnyChatFeaturePatchEnabled()) {
            return;
        }
        try {
            ChatViewEnhancer.onRnViewTestId(view, testId);
        } catch (Throwable t) {
            Log.w(ChatFeaturesConfig.TAG, "Failed enhancing chat view", t);
        }
    }
}
