package app.dabrogost.extension.twitch.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Reflection-free list filters for Twitch's Compose button rows above chat.
 *
 * <p>The {@code shouldKeep*} predicates have their bytecode bodies replaced at patch time with
 * exact {@code instance-of} checks against the dynamically resolved Follow/Notification button
 * classes.
 */
public final class UiFilterHelpers {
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
}
