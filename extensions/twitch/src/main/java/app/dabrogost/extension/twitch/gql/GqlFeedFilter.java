package app.dabrogost.extension.twitch.gql;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.net.URI;
import java.util.Locale;

/**
 * Pure JSON response filter for Twitch GraphQL payloads (both live OkHttp responses and
 * React Native preloaded feed JSON).
 */
public final class GqlFeedFilter {
    private GqlFeedFilter() {
    }

    public static final class Flags {
        public final boolean hideStories;
        public final boolean hideFollowingTurbo;
        public final boolean hideContinueWatching;
        public final boolean hideOfflineChannels;
        public final boolean hidePromoBanners;
        public final boolean hideGiftLeaderboard;
        public final boolean hideExtensionIcons;
        public final boolean hideExtensionPanels;
        public final boolean hideExtensionVideoOverlays;

        public Flags(
                boolean hideStories,
                boolean hideFollowingTurbo,
                boolean hideContinueWatching,
                boolean hideOfflineChannels,
                boolean hidePromoBanners,
                boolean hideGiftLeaderboard,
                boolean hideExtensionIcons,
                boolean hideExtensionPanels,
                boolean hideExtensionVideoOverlays
        ) {
            this.hideStories = hideStories;
            this.hideFollowingTurbo = hideFollowingTurbo;
            this.hideContinueWatching = hideContinueWatching;
            this.hideOfflineChannels = hideOfflineChannels;
            this.hidePromoBanners = hidePromoBanners;
            this.hideGiftLeaderboard = hideGiftLeaderboard;
            this.hideExtensionIcons = hideExtensionIcons;
            this.hideExtensionPanels = hideExtensionPanels;
            this.hideExtensionVideoOverlays = hideExtensionVideoOverlays;
        }

        public static Flags fromConfig() {
            return new Flags(
                    GqlFeedFilterConfig.isHideStoriesEnabled(),
                    GqlFeedFilterConfig.isHideFollowingTurboEnabled(),
                    GqlFeedFilterConfig.isHideContinueWatchingEnabled(),
                    GqlFeedFilterConfig.isHideOfflineChannelsEnabled(),
                    GqlFeedFilterConfig.isHidePromoBannersEnabled(),
                    GqlFeedFilterConfig.isHideGiftLeaderboardEnabled(),
                    GqlFeedFilterConfig.isHideExtensionIconsEnabled(),
                    GqlFeedFilterConfig.isHideExtensionPanelsEnabled(),
                    GqlFeedFilterConfig.isHideExtensionVideoOverlaysEnabled()
            );
        }

        public boolean hideAnyExtension() {
            return hideExtensionIcons || hideExtensionPanels || hideExtensionVideoOverlays;
        }

        public boolean hideAllExtensions() {
            return hideExtensionIcons && hideExtensionPanels && hideExtensionVideoOverlays;
        }

        public boolean isAnyEnabled() {
            return hideStories
                    || hideFollowingTurbo
                    || hideContinueWatching
                    || hideOfflineChannels
                    || hidePromoBanners
                    || hideGiftLeaderboard
                    || hideAnyExtension();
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

    public static boolean shouldInspectRequest(String requestJson) {
        return shouldInspectRequest(requestJson, Flags.fromConfig());
    }

    public static boolean shouldInspectRequest(String requestJson, Flags flags) {
        if (requestJson == null || requestJson.isEmpty() || !flags.isAnyEnabled()) {
            return false;
        }
        if (flags.hideStories && (requestJson.contains("StoryShelfPreviews")
                || requestJson.contains("RecapsPreviews")
                || requestJson.contains("SelfStoryShelfPreview")
                || requestJson.contains("MwebDiscoveryFeedPreloadQuery")
                || requestJson.contains("StoriesCreationAccess")
                || requestJson.contains("storyPreviewsWithOrder")
                || requestJson.contains("storyPreviewForChannel"))) {
            return true;
        }
        if (flags.hideFollowingTurbo && requestJson.contains("TurboUpsellButton")) {
            return true;
        }
        if (flags.hideContinueWatching && (requestJson.contains("ContinueWatchingFeedVod")
                || requestJson.contains("ResumeWatchingVideosQuery")
                || requestJson.contains("DiscoveryFeedFollowedLiveChannels")
                || requestJson.contains("TabletHomeRowChannelRecsQuery")
                || requestJson.contains("viewedVideos"))) {
            return true;
        }
        if (flags.hideOfflineChannels && requestJson.contains("MwebFollowedOfflineChannelsQuery")) {
            return true;
        }
        if (flags.hidePromoBanners && (requestJson.contains("TargetedPromotionOffer")
                || requestJson.contains("CreatorLedPromoStatus"))) {
            return true;
        }
        if (flags.hideGiftLeaderboard && requestJson.contains("ChannelLeaderboards")) {
            return true;
        }
        if (flags.hideAnyExtension() && (requestJson.contains("MobileExtensionsForChannel")
                || requestJson.contains("ChannelExtensionsQuery")
                || requestJson.contains("selfInstalledExtensions"))) {
            return true;
        }
        return false;
    }

    public static String filterPreloadedFeedJson(String preloadedJson) {
        return filterPreloadedFeedJson(preloadedJson, Flags.fromConfig());
    }

    public static String filterPreloadedFeedJson(String preloadedJson, Flags flags) {
        if (preloadedJson == null || preloadedJson.isEmpty() || !flags.hideStories) {
            return preloadedJson;
        }
        try {
            Object parsed = new JSONTokener(preloadedJson).nextValue();
            if (!(parsed instanceof JSONObject)) {
                return preloadedJson;
            }
            JSONObject root = (JSONObject) parsed;
            JSONObject data = root.optJSONObject("data");
            JSONObject target = data != null ? data : root;
            if (stripStoriesData(target)) {
                return root.toString();
            }
        } catch (Throwable ignored) {
        }
        return preloadedJson;
    }

    public static String filterResponseJson(String requestJson, String responseJson) {
        return filterResponseJson(requestJson, responseJson, Flags.fromConfig());
    }

    public static String filterResponseJson(String requestJson, String responseJson, Flags flags) {
        if (responseJson == null || responseJson.isEmpty() || !flags.isAnyEnabled()) {
            return null;
        }
        try {
            String[] opNames = extractOperationNames(requestJson);
            Object parsed = new JSONTokener(responseJson).nextValue();
            if (parsed instanceof JSONObject) {
                String opName = opNames != null && opNames.length > 0 ? opNames[0] : "";
                if (filterSingleResponse((JSONObject) parsed, opName, flags)) {
                    return parsed.toString();
                }
                return null;
            }
            if (parsed instanceof JSONArray) {
                JSONArray arr = (JSONArray) parsed;
                boolean modified = false;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject item = arr.optJSONObject(i);
                    if (item == null) {
                        continue;
                    }
                    String opName = (opNames != null && i < opNames.length) ? opNames[i] : "";
                    if (filterSingleResponse(item, opName, flags)) {
                        modified = true;
                    }
                }
                return modified ? arr.toString() : null;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String[] extractOperationNames(String requestJson) {
        if (requestJson == null || requestJson.isEmpty()) {
            return null;
        }
        try {
            Object parsed = new JSONTokener(requestJson).nextValue();
            if (parsed instanceof JSONObject) {
                return new String[]{((JSONObject) parsed).optString("operationName", "")};
            }
            if (parsed instanceof JSONArray) {
                JSONArray arr = (JSONArray) parsed;
                String[] names = new String[arr.length()];
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject item = arr.optJSONObject(i);
                    names[i] = item != null ? item.optString("operationName", "") : "";
                }
                return names;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean filterSingleResponse(JSONObject envelope, String opName, Flags flags)
            throws JSONException {
        JSONObject data = envelope.optJSONObject("data");
        if (data == null) {
            return false;
        }
        boolean modified = false;

        if (flags.hideStories) {
            modified |= stripStoriesData(data);
        }

        if (flags.hideFollowingTurbo && "TurboUpsellButton".equals(opName)) {
            JSONObject subProduct = data.optJSONObject("subscriptionProduct");
            if (subProduct != null && subProduct.has("offers")) {
                subProduct.put("offers", new JSONArray());
                modified = true;
            }
        }

        if (flags.hideContinueWatching) {
            JSONObject currentUser = data.optJSONObject("currentUser");
            if (currentUser != null) {
                JSONObject viewedVideos = currentUser.optJSONObject("viewedVideos");
                if (viewedVideos != null && viewedVideos.has("edges")) {
                    viewedVideos.put("edges", new JSONArray());
                    modified = true;
                }
            }
        }

        if (flags.hideOfflineChannels && "MwebFollowedOfflineChannelsQuery".equals(opName)) {
            JSONObject user = data.optJSONObject("user");
            if (user != null) {
                JSONObject follows = user.optJSONObject("follows");
                if (follows != null) {
                    if (follows.has("edges")) {
                        follows.put("edges", new JSONArray());
                        modified = true;
                    }
                    JSONObject pageInfo = follows.optJSONObject("pageInfo");
                    if (pageInfo != null) {
                        pageInfo.put("hasNextPage", false);
                        pageInfo.put("endCursor", JSONObject.NULL);
                        modified = true;
                    }
                }
            }
        }

        if (flags.hidePromoBanners) {
            if ("TargetedPromotionOffer".equals(opName)) {
                JSONObject user = data.optJSONObject("user");
                JSONArray products = user != null ? user.optJSONArray("subscriptionProducts") : null;
                if (products != null) {
                    for (int i = 0; i < products.length(); i++) {
                        JSONObject prod = products.optJSONObject(i);
                        if (prod != null && prod.has("offers")) {
                            prod.put("offers", new JSONArray());
                            modified = true;
                        }
                    }
                }
            } else if ("CreatorLedPromoStatus".equals(opName)) {
                JSONObject user = data.optJSONObject("user");
                JSONObject channel = user != null ? user.optJSONObject("channel") : null;
                JSONObject promo = channel != null ? channel.optJSONObject("creatorPromotion") : null;
                if (promo != null && !promo.isNull("currentActivation")) {
                    promo.put("currentActivation", JSONObject.NULL);
                    modified = true;
                }
            }
        }

        if (flags.hideGiftLeaderboard && "ChannelLeaderboards".equals(opName)) {
            JSONObject user = data.optJSONObject("user");
            if (user != null) {
                JSONObject settings = user.optJSONObject("settings");
                JSONObject lbSettings = settings != null ? settings.optJSONObject("leaderboard") : null;
                if (lbSettings != null) {
                    lbSettings.put("isCheerEnabled", false);
                    lbSettings.put("isSubGiftEnabled", false);
                    lbSettings.put("isClipEnabled", false);
                    modified = true;
                }
                JSONObject channel = user.optJSONObject("channel");
                JSONObject lbSet = channel != null ? channel.optJSONObject("leaderboardSet") : null;
                if (lbSet != null) {
                    modified |= clearLeaderboardEdges(lbSet.optJSONObject("bits"));
                    modified |= clearLeaderboardEdges(lbSet.optJSONObject("subGift"));
                    modified |= clearLeaderboardEdges(lbSet.optJSONObject("clip"));
                }
            }
        }

        if (flags.hideAnyExtension()) {
            // RN MobileExtensionsForChannel: data.user.channel.selfInstalledExtensions
            JSONObject user = data.optJSONObject("user");
            JSONObject userChannel = user != null ? user.optJSONObject("channel") : null;
            if (userChannel != null && userChannel.has("selfInstalledExtensions")) {
                modified |= filterExtensionsContainer(userChannel, flags);
            }
            // Native ChannelExtensionsQuery: data.channel.selfInstalledExtensions
            JSONObject topChannel = data.optJSONObject("channel");
            if (topChannel != null && topChannel.has("selfInstalledExtensions")) {
                modified |= filterExtensionsContainer(topChannel, flags);
            }
        }

        return modified;
    }

    private static boolean stripStoriesData(JSONObject data) throws JSONException {
        boolean modified = false;
        JSONObject storyPreviews = data.optJSONObject("storyPreviewsWithOrder");
        if (storyPreviews != null) {
            JSONArray previews = storyPreviews.optJSONArray("previews");
            if (previews != null && previews.length() > 0) {
                storyPreviews.put("previews", new JSONArray());
                modified = true;
            }
            if (storyPreviews.optBoolean("hasNextPage", false)) {
                storyPreviews.put("hasNextPage", false);
                modified = true;
            }
        }
        if (data.has("storyPreviewForChannel") && !data.isNull("storyPreviewForChannel")) {
            data.put("storyPreviewForChannel", JSONObject.NULL);
            modified = true;
        }
        JSONObject creationAccess = data.optJSONObject("storiesCreationAccess");
        if (creationAccess != null) {
            JSONArray eligibilities = creationAccess.optJSONArray("eligibilities");
            if (eligibilities != null && eligibilities.length() > 0) {
                creationAccess.put("eligibilities", new JSONArray());
                modified = true;
            }
        }
        return modified;
    }

    private static boolean clearLeaderboardEdges(JSONObject lb) throws JSONException {
        if (lb == null) {
            return false;
        }
        JSONObject items = lb.optJSONObject("items");
        if (items != null && items.has("edges")) {
            items.put("edges", new JSONArray());
            return true;
        }
        return false;
    }

    private static boolean filterExtensionsContainer(JSONObject channelObj, Flags flags)
            throws JSONException {
        JSONArray installed = channelObj.optJSONArray("selfInstalledExtensions");
        if (installed == null || installed.length() == 0) {
            return false;
        }
        if (flags.hideAllExtensions()) {
            channelObj.put("selfInstalledExtensions", new JSONArray());
            return true;
        }

        JSONArray kept = new JSONArray();
        boolean removedAny = false;
        for (int i = 0; i < installed.length(); i++) {
            JSONObject entry = installed.optJSONObject(i);
            if (entry == null) {
                continue;
            }
            if (shouldRemoveExtensionEntry(entry, flags)) {
                removedAny = true;
            } else {
                kept.put(entry);
            }
        }
        if (removedAny) {
            channelObj.put("selfInstalledExtensions", kept);
            return true;
        }
        return false;
    }

    private static boolean shouldRemoveExtensionEntry(JSONObject entry, Flags flags) {
        JSONObject installation = entry.optJSONObject("installation");
        JSONObject activation = installation != null ? installation.optJSONObject("activationConfig") : null;
        String anchor = activation != null ? activation.optString("anchor", "").toLowerCase(Locale.ROOT) : "";
        if (anchor.isEmpty()) {
            // Native ChannelExtensionsQuery does not select anchor; hide when both icons & panels are hidden.
            return flags.hideExtensionIcons && flags.hideExtensionPanels;
        }
        if ("video_overlay".equals(anchor) || "component".equals(anchor)) {
            return flags.hideExtensionVideoOverlays;
        }
        if ("panel".equals(anchor) || "mobile".equals(anchor)) {
            return flags.hideExtensionPanels;
        }
        return flags.hideAllExtensions();
    }
}
