package app.dabrogost.extension.twitch.ui;

import android.view.View;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.WeakHashMap;

/**
 * Reflection-free UI filters for Twitch's Compose button rows above chat and React Native
 * Fabric player overlay controls.
 *
 * <p>The {@code shouldKeep*} and {@code isHideRn*} predicates have their bytecode bodies replaced
 * at patch time by their respective Morphe patches.
 */
public final class UiFilterHelpers {
    private static final WeakHashMap<View, View.OnLayoutChangeListener> HIDDEN_RN_VIEWS =
            new WeakHashMap<>();

    private UiFilterHelpers() {
    }

    public static ArrayList<Object> filterMetadataButtons(ArrayList<?> buttons) {
        if (buttons == null || buttons.isEmpty()) {
            return new ArrayList<>();
        }
        ArrayList<Object> kept = new ArrayList<>(buttons.size());
        for (int i = 0; i < buttons.size(); i++) {
            Object item = buttons.get(i);
            if (item != null && shouldKeepMetadataButton(item)) {
                kept.add(item);
            }
        }
        return kept;
    }

    public static List<Object> filterChatHeaderButtons(List<?> buttons) {
        if (buttons == null || buttons.isEmpty()) {
            return Collections.emptyList();
        }
        ArrayList<Object> kept = new ArrayList<>(buttons.size());
        for (int i = 0; i < buttons.size(); i++) {
            Object item = buttons.get(i);
            if (item != null && shouldKeepChatHeaderButton(item)) {
                kept.add(item);
            }
        }
        return kept;
    }

    public static boolean shouldKeepMetadataButton(Object button) {
        return true;
    }

    public static boolean shouldKeepChatHeaderButton(Object button) {
        return true;
    }

    public static boolean isHideRnCastButtonEnabled() {
        return false;
    }

    public static boolean isHideRnShareButtonEnabled() {
        return false;
    }

    public static boolean isHideRnCreateClipButtonEnabled() {
        return false;
    }

    public static boolean isHideRnRecapsShelfEnabled() {
        return false;
    }

    public static boolean isHideRnHypeTrainEnabled() {
        return false;
    }

    public static boolean isShowRnProxyStatusEnabled() {
        return false;
    }

    public static boolean isShowProxyStatusWhenDisabledEnabled() {
        return true;
    }

    public static boolean shouldHideRnTestId(String testId) {
        return shouldHideRnTestId(
                testId,
                isHideRnCastButtonEnabled(),
                isHideRnShareButtonEnabled(),
                isHideRnCreateClipButtonEnabled(),
                isHideRnRecapsShelfEnabled(),
                isHideRnHypeTrainEnabled()
        );
    }

    public static boolean shouldHideRnTestId(
            String testId,
            boolean hideCast,
            boolean hideShare,
            boolean hideClip
    ) {
        return shouldHideRnTestId(testId, hideCast, hideShare, hideClip, false, false);
    }

    public static boolean shouldHideRnTestId(
            String testId,
            boolean hideCast,
            boolean hideShare,
            boolean hideClip,
            boolean hideRecapsShelf
    ) {
        return shouldHideRnTestId(testId, hideCast, hideShare, hideClip, hideRecapsShelf, false);
    }

    public static boolean shouldHideRnTestId(
            String testId,
            boolean hideCast,
            boolean hideShare,
            boolean hideClip,
            boolean hideRecapsShelf,
            boolean hideHypeTrain
    ) {
        if (testId == null || testId.isEmpty()) {
            return false;
        }
        if (hideCast && ("player-controls-cast".equals(testId)
                || "skyline-controls-overlay-cast".equals(testId)
                || testId.endsWith("-controls-cast")
                || testId.endsWith("-controls-overlay-cast"))) {
            return true;
        }
        if (hideShare && ("player-controls-share".equals(testId)
                || "skyline-controls-overlay-share".equals(testId)
                || testId.endsWith("-controls-share")
                || testId.endsWith("-controls-overlay-share"))) {
            return true;
        }
        if (hideClip && ("theatre-clip-button".equals(testId)
                || "theatre-clip-button-overlay-region".equals(testId)
                || "player-controls-clips".equals(testId))) {
            return true;
        }
        if (hideRecapsShelf && ("feed-recaps-shelf-absorb".equals(testId)
                || "feed-recaps-shelf".equals(testId)
                || "feed-recaps-shelf-ftue".equals(testId))) {
            return true;
        }
        if (hideHypeTrain && ("skyline-hype-train".equals(testId)
                || "hype-train-overlay".equals(testId)
                || "hype-train-callout".equals(testId))) {
            return true;
        }
        return false;
    }

    /**
     * Hooked from {@code com.facebook.react.uimanager.BaseViewManager.setTestId(View, String)} to
     * hide targeted React Native player overlay buttons (Cast, Share, Create Clip) and cleanly
     * restore recycled views if reassigned a different {@code testID}.
     */
    public static void onRnViewTestId(View view, String testId) {
        if (view == null) {
            return;
        }
        if (isShowRnProxyStatusEnabled()) {
            ProxyStatusOverlayBadge.onRnViewTestId(view, testId);
        }
        if (shouldHideRnTestId(testId)) {
            applyHiddenState(view);
            synchronized (HIDDEN_RN_VIEWS) {
                if (!HIDDEN_RN_VIEWS.containsKey(view)) {
                    View.OnLayoutChangeListener guard = (v, l, t, r, b, ol, ot, or_, ob) -> {
                        if (v.getVisibility() != View.GONE) {
                            v.setVisibility(View.GONE);
                        }
                        if (v.getAlpha() != 0f) {
                            v.setAlpha(0f);
                        }
                    };
                    HIDDEN_RN_VIEWS.put(view, guard);
                    view.addOnLayoutChangeListener(guard);
                }
            }
            return;
        }

        View.OnLayoutChangeListener existing;
        synchronized (HIDDEN_RN_VIEWS) {
            existing = HIDDEN_RN_VIEWS.remove(view);
        }
        if (existing != null) {
            view.removeOnLayoutChangeListener(existing);
            view.setVisibility(View.VISIBLE);
            view.setAlpha(1f);
            view.setClickable(true);
        }
    }

    private static void applyHiddenState(View view) {
        view.setVisibility(View.GONE);
        view.setAlpha(0f);
        view.setClickable(false);
        view.setFocusable(false);
    }
}
