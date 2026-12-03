package app.dabrogost.extension.twitch.gql;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class GqlFeedFilterTest {
    private static GqlFeedFilter.Flags flags(
            boolean stories,
            boolean turbo,
            boolean continueWatching,
            boolean offline,
            boolean promo,
            boolean leaderboard,
            boolean extIcons,
            boolean extPanels,
            boolean extOverlays
    ) {
        return new GqlFeedFilter.Flags(
                stories,
                turbo,
                continueWatching,
                offline,
                promo,
                leaderboard,
                extIcons,
                extPanels,
                extOverlays
        );
    }

    @Test
    public void targetUrlCheck() {
        assertTrue(GqlFeedFilter.isTargetGqlRequest("POST", "https://gql.twitch.tv/gql"));
        assertTrue(GqlFeedFilter.isTargetGqlRequest("POST", "https://gql-1up7d8v0zlno210x.twitch.tv/gql"));
        assertFalse(GqlFeedFilter.isTargetGqlRequest("GET", "https://gql.twitch.tv/gql"));
        assertFalse(GqlFeedFilter.isTargetGqlRequest("POST", "https://api.twitch.tv/gql"));
    }

    @Test
    public void filtersStoriesInLiveAndPreloadedResponses() throws Exception {
        GqlFeedFilter.Flags f = flags(true, false, false, false, false, false, false, false, false);

        String req = "{\"operationName\":\"StoryShelfPreviews\"}";
        assertTrue(GqlFeedFilter.shouldInspectRequest(req, f));
        assertFalse(GqlFeedFilter.shouldInspectRequest("{\"operationName\":\"PlaybackAccessToken\"}", f));

        String resp = "{\"data\":{\"storyPreviewsWithOrder\":{\"previews\":[{\"id\":\"1\"}],\"hasNextPage\":true,\"isFresh\":true}}}";
        String out = GqlFeedFilter.filterResponseJson(req, resp, f);
        assertNotNull(out);
        JSONObject parsed = new JSONObject(out).getJSONObject("data").getJSONObject("storyPreviewsWithOrder");
        assertEquals(0, parsed.getJSONArray("previews").length());
        assertFalse(parsed.getBoolean("hasNextPage"));

        String preload = "{\"data\":{\"feedItems\":{\"edges\":[]},\"storyPreviewsWithOrder\":{\"previews\":[{\"id\":\"s1\"}],\"hasNextPage\":true},\"storiesCreationAccess\":{\"eligibilities\":[\"CREATE\"]}}}";
        String filteredPreload = GqlFeedFilter.filterPreloadedFeedJson(preload, f);
        JSONObject pData = new JSONObject(filteredPreload).getJSONObject("data");
        assertEquals(0, pData.getJSONObject("storyPreviewsWithOrder").getJSONArray("previews").length());
        assertEquals(0, pData.getJSONObject("storiesCreationAccess").getJSONArray("eligibilities").length());
    }

    @Test
    public void filtersFollowingTurboContinueWatchingAndOfflineInBatch() throws Exception {
        GqlFeedFilter.Flags f = flags(false, true, true, true, false, false, false, false, false);

        String req = "["
                + "{\"operationName\":\"TurboUpsellButton\"},"
                + "{\"operationName\":\"ContinueWatchingFeedVod\"},"
                + "{\"operationName\":\"MwebFollowedOfflineChannelsQuery\"},"
                + "{\"operationName\":\"MWebTurboSubscriptionProduct\"}"
                + "]";
        assertTrue(GqlFeedFilter.shouldInspectRequest(req, f));

        String resp = "["
                + "{\"data\":{\"subscriptionProduct\":{\"id\":\"turbo\",\"offers\":[{\"id\":\"o1\",\"eligibility\":{\"isEligible\":true}}]}}},"
                + "{\"data\":{\"currentUser\":{\"id\":\"u1\",\"viewedVideos\":{\"edges\":[{\"node\":{\"id\":\"v1\"}}]}}}},"
                + "{\"data\":{\"user\":{\"id\":\"u1\",\"follows\":{\"pageInfo\":{\"hasNextPage\":true,\"endCursor\":\"c1\"},\"edges\":[{\"node\":{\"id\":\"off1\"}}]}}}},"
                + "{\"data\":{\"subscriptionProduct\":{\"id\":\"turbo\",\"offers\":[{\"id\":\"settings-offer\"}]}}}"
                + "]";
        String out = GqlFeedFilter.filterResponseJson(req, resp, f);
        assertNotNull(out);
        JSONArray arr = new JSONArray(out);
        assertEquals(0, arr.getJSONObject(0).getJSONObject("data").getJSONObject("subscriptionProduct").getJSONArray("offers").length());
        assertEquals(0, arr.getJSONObject(1).getJSONObject("data").getJSONObject("currentUser").getJSONObject("viewedVideos").getJSONArray("edges").length());
        JSONObject offlineFollows = arr.getJSONObject(2).getJSONObject("data").getJSONObject("user").getJSONObject("follows");
        assertEquals(0, offlineFollows.getJSONArray("edges").length());
        assertFalse(offlineFollows.getJSONObject("pageInfo").getBoolean("hasNextPage"));
        // Settings Turbo query must remain untouched
        assertEquals(1, arr.getJSONObject(3).getJSONObject("data").getJSONObject("subscriptionProduct").getJSONArray("offers").length());
    }

    @Test
    public void filtersPromoBannersAndLeaderboards() throws Exception {
        GqlFeedFilter.Flags f = flags(false, false, false, false, true, true, false, false, false);

        String promoReq = "{\"operationName\":\"CreatorLedPromoStatus\"}";
        String promoResp = "{\"data\":{\"user\":{\"channel\":{\"creatorPromotion\":{\"currentActivation\":{\"id\":\"act1\"}}}}}}";
        String promoOut = GqlFeedFilter.filterResponseJson(promoReq, promoResp, f);
        assertNotNull(promoOut);
        assertTrue(new JSONObject(promoOut).getJSONObject("data").getJSONObject("user")
                .getJSONObject("channel").getJSONObject("creatorPromotion").isNull("currentActivation"));

        String lbReq = "{\"operationName\":\"ChannelLeaderboards\"}";
        String lbResp = "{\"data\":{\"user\":{\"settings\":{\"leaderboard\":{\"isCheerEnabled\":true,\"isSubGiftEnabled\":true,\"isClipEnabled\":true}},"
                + "\"channel\":{\"leaderboardSet\":{\"bits\":{\"items\":{\"edges\":[{\"node\":{}}]}},\"subGift\":{\"items\":{\"edges\":[{\"node\":{}}]}}}}}}}";
        String lbOut = GqlFeedFilter.filterResponseJson(lbReq, lbResp, f);
        assertNotNull(lbOut);
        JSONObject user = new JSONObject(lbOut).getJSONObject("data").getJSONObject("user");
        assertFalse(user.getJSONObject("settings").getJSONObject("leaderboard").getBoolean("isSubGiftEnabled"));
        assertEquals(0, user.getJSONObject("channel").getJSONObject("leaderboardSet")
                .getJSONObject("subGift").getJSONObject("items").getJSONArray("edges").length());
    }

    @Test
    public void filtersExtensionsAllOrByAnchor() throws Exception {
        String req = "{\"operationName\":\"MobileExtensionsForChannel\"}";
        String resp = "{\"data\":{\"user\":{\"channel\":{\"selfInstalledExtensions\":["
                + "{\"installation\":{\"activationConfig\":{\"anchor\":\"video_overlay\"}}},"
                + "{\"installation\":{\"activationConfig\":{\"anchor\":\"panel\"}}}"
                + "]}}}}";

        // Video overlays only
        GqlFeedFilter.Flags overlayOnly = flags(false, false, false, false, false, false, false, false, true);
        String outOverlayOnly = GqlFeedFilter.filterResponseJson(req, resp, overlayOnly);
        assertNotNull(outOverlayOnly);
        JSONArray kept = new JSONObject(outOverlayOnly).getJSONObject("data").getJSONObject("user")
                .getJSONObject("channel").getJSONArray("selfInstalledExtensions");
        assertEquals(1, kept.length());
        assertEquals("panel", kept.getJSONObject(0).getJSONObject("installation")
                .getJSONObject("activationConfig").getString("anchor"));

        // All extensions hidden
        GqlFeedFilter.Flags allExt = flags(false, false, false, false, false, false, true, true, true);
        String outAll = GqlFeedFilter.filterResponseJson(req, resp, allExt);
        assertNotNull(outAll);
        assertEquals(0, new JSONObject(outAll).getJSONObject("data").getJSONObject("user")
                .getJSONObject("channel").getJSONArray("selfInstalledExtensions").length());

        // Disabled passes through untouched (returns null)
        GqlFeedFilter.Flags none = flags(false, false, false, false, false, false, false, false, false);
        assertNull(GqlFeedFilter.filterResponseJson(req, resp, none));
    }

    @Test
    public void filtersResumeWatchingAndFollowedFeedContinueWatchingQueries() throws Exception {
        GqlFeedFilter.Flags f = flags(false, false, true, false, false, false, false, false, false);

        for (String opName : new String[]{
                "ResumeWatchingVideosQuery",
                "DiscoveryFeedFollowedLiveChannels",
                "TabletHomeRowChannelRecsQuery",
                "ContinueWatchingFeedVod"
        }) {
            String req = "{\"operationName\":\"" + opName + "\",\"extensions\":{\"persistedQuery\":{\"version\":1}}}";
            assertTrue("Should inspect " + opName, GqlFeedFilter.shouldInspectRequest(req, f));

            String resp = "{\"data\":{\"currentUser\":{\"viewedVideos\":{\"edges\":[{\"node\":{\"id\":\"v1\"}}]}}}}";
            String out = GqlFeedFilter.filterResponseJson(req, resp, f);
            assertNotNull("Should filter " + opName, out);
            assertEquals(
                    0,
                    new JSONObject(out)
                            .getJSONObject("data")
                            .getJSONObject("currentUser")
                            .getJSONObject("viewedVideos")
                            .getJSONArray("edges")
                            .length()
            );
        }
    }
}
