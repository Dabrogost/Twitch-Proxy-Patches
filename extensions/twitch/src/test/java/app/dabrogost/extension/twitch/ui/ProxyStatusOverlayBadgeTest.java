package app.dabrogost.extension.twitch.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import app.dabrogost.extension.twitch.proxy.ProxyConfig;
import app.dabrogost.extension.twitch.proxy.ProxyConnectionStatus;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public final class ProxyStatusOverlayBadgeTest {
    private boolean prevEnabled;
    private String prevUrl;

    @Before
    public void setUp() {
        prevEnabled = ProxyConfig.isEnabledFlag();
        prevUrl = ProxyConfig.getConfiguredUrl();
        ProxyConfig.saveSettings(false, "");
    }

    @After
    public void tearDown() {
        ProxyConfig.saveSettings(prevEnabled, prevUrl);
    }

    @Test
    public void matchesOnlyPrimaryPlayerOverlayHosts() {
        assertTrue(ProxyStatusOverlayBadge.isProxyOverlayHostTestId("player-controls-top-section"));
        assertTrue(ProxyStatusOverlayBadge.isProxyOverlayHostTestId("skyline-controls-overlay"));

        assertFalse(ProxyStatusOverlayBadge.isProxyOverlayHostTestId("player-controls-overlay"));
        assertFalse(ProxyStatusOverlayBadge.isProxyOverlayHostTestId("mini-player-expand"));
        assertFalse(ProxyStatusOverlayBadge.isProxyOverlayHostTestId("player-controls-settings"));
        assertFalse(ProxyStatusOverlayBadge.isProxyOverlayHostTestId(null));
    }

    @Test
    public void formatsLabelsAndColorsForEachState() {
        ProxyConfig.saveSettings(false, "");
        assertEquals(
                "Proxy Off",
                ProxyStatusOverlayBadge.formatBadgeLabel(ProxyConnectionStatus.getSnapshot(), true)
        );
        assertNull(
                ProxyStatusOverlayBadge.formatBadgeLabel(ProxyConnectionStatus.getSnapshot(), false)
        );
        assertEquals(
                ProxyStatusOverlayBadge.COLOR_DISABLED,
                ProxyStatusOverlayBadge.dotColorForState(ProxyConnectionStatus.State.DISABLED)
        );

        ProxyConfig.saveSettings(true, "https://proxy.example.com:443");
        ProxyConfig.ParsedProxy active = ProxyConfig.getActiveProxy();
        assertEquals(
                "Proxy...",
                ProxyStatusOverlayBadge.formatBadgeLabel(ProxyConnectionStatus.getSnapshot(), false)
        );
        assertEquals(
                ProxyStatusOverlayBadge.COLOR_STANDBY,
                ProxyStatusOverlayBadge.dotColorForState(ProxyConnectionStatus.State.STANDBY)
        );

        ProxyConnectionStatus.recordSuccess(active);
        assertEquals(
                "Proxy",
                ProxyStatusOverlayBadge.formatBadgeLabel(ProxyConnectionStatus.getSnapshot(), false)
        );
        assertEquals(
                ProxyStatusOverlayBadge.COLOR_CONNECTED,
                ProxyStatusOverlayBadge.dotColorForState(ProxyConnectionStatus.State.CONNECTED)
        );

        ProxyConnectionStatus.recordFailureSummary(active, "HTTP 407");
        assertEquals(
                "Proxy Err",
                ProxyStatusOverlayBadge.formatBadgeLabel(ProxyConnectionStatus.getSnapshot(), false)
        );
        assertEquals(
                ProxyStatusOverlayBadge.COLOR_ERROR,
                ProxyStatusOverlayBadge.dotColorForState(ProxyConnectionStatus.State.ERROR)
        );
    }

    @Test
    public void horizontalPositionStaysCenteredWhenUnobstructedAndNudgesIntoClearGap() {
        // Unobstructed top bar (host=1080, pill=200, left icon ends at 144, right cluster starts at 780)
        assertEquals(
                440,
                ProxyStatusOverlayBadge.computeHorizontalLeft(1080, 200, 144, 780, 12)
        );

        // Asymmetric right icon cluster (left icon ends at 120, right cluster starts at 600 -> centered 440..640 collides!)
        // Should center cleanly inside [120, 600] -> 120 + (480 - 200) / 2 = 260
        assertEquals(
                260,
                ProxyStatusOverlayBadge.computeHorizontalLeft(1080, 200, 120, 600, 12)
        );
    }
}
