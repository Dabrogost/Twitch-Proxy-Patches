package app.dabrogost.extension.twitch.gql;

import java.util.List;

/**
 * Installs {@link MorpheGqlFilterInterceptor#INSTANCE} onto every OkHttpClient.Builder
 * constructed by Twitch and React Native.
 */
public final class MorpheGqlFilterHooks {
    private MorpheGqlFilterHooks() {
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void installOnBuilder(List interceptors) {
        if (interceptors != null) {
            interceptors.remove(MorpheGqlFilterInterceptor.INSTANCE);
            interceptors.add(MorpheGqlFilterInterceptor.INSTANCE);
        }
    }
}
