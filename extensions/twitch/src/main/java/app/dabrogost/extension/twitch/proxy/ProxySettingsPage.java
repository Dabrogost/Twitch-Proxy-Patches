package app.dabrogost.extension.twitch.proxy;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Native Twitch settings destination and proxy form. */
public final class ProxySettingsPage {
    private ProxySettingsPage() {
    }

    public static int composeRowIcon(Object twitchCallback) {
        try {
            Activity activity = findHost(twitchCallback).activity;
            int twitchIcon = activity.getResources().getIdentifier(
                    "settings", "drawable", activity.getPackageName());
            if (twitchIcon != 0) {
                return twitchIcon;
            }
        } catch (RuntimeException ignored) {
            // Fall back to a platform icon if Twitch changes its callback structure.
        }
        return android.R.drawable.ic_menu_manage;
    }

    public static Object createComposeClickCallback(Object twitchCallback) {
        if (twitchCallback == null) {
            throw new IllegalArgumentException("Twitch Settings callback is missing");
        }
        Class<?> callbackType = findComposeCallbackType(twitchCallback.getClass());
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                switch (method.getName()) {
                    case "toString": return "TwitchProxySettingsCallback";
                    case "hashCode": return System.identityHashCode(proxy);
                    case "equals": return args != null && args.length == 1 && proxy == args[0];
                    default: return null;
                }
            }
            if ("invoke".equals(method.getName()) && method.getParameterTypes().length == 0) {
                open(twitchCallback);
                return kotlinUnit(twitchCallback.getClass().getClassLoader());
            }
            throw new UnsupportedOperationException(method.toString());
        };
        return Proxy.newProxyInstance(
                twitchCallback.getClass().getClassLoader(),
                new Class<?>[]{callbackType},
                handler);
    }

    /** Called by the patch-injected Fragment subclass when Twitch pushes this destination. */
    public static View createView(Object fragment) {
        Activity activity = activityFrom(fragment);
        if (activity == null) {
            throw new IllegalStateException("Proxy settings page is not attached to an Activity");
        }
        int gap = dp(activity, 12);
        int side = dp(activity, 20);

        LinearLayout page = new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setFocusableInTouchMode(true);
        page.setBackgroundColor(themeColor(activity, android.R.attr.colorBackground, 0xFF0E0E10));

        LinearLayout toolbar = new LinearLayout(activity);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(activity, 20), 0, side, 0);
        TextView title = new TextView(activity);
        title.setText("Proxy");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setTextColor(themeColor(activity, android.R.attr.textColorPrimary, 0xFFFFFFFF));
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        toolbar.addView(title, titleParams);
        page.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 64)));

        ScrollView scroll = new ScrollView(activity);
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(side, gap, side, dp(activity, 28));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Switch enable = new Switch(activity);
        enable.setText("Enable HTTPS Proxy");
        enable.setChecked(ProxyConfig.isEnabledFlag());
        content.addView(enable, rowParams(gap));

        EditText hostInput = field(activity, "proxy.example.com", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_URI);
        EditText portInput = field(activity, "443", InputType.TYPE_CLASS_NUMBER);
        EditText userInput = field(activity, "Username (optional)", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        EditText passInput = field(activity, "Password (optional)", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passInput.setTransformationMethod(PasswordTransformationMethod.getInstance());

        label(content, activity, "Proxy host or full https:// URL", gap);
        content.addView(hostInput, rowParams(gap));
        label(content, activity, "Port", gap);
        content.addView(portInput, rowParams(gap));
        label(content, activity, "Username (optional)", gap);
        content.addView(userInput, rowParams(gap));
        label(content, activity, "Password (optional)", gap);
        content.addView(passInput, rowParams(gap));

        ProxyConfig.ParsedProxy saved = ProxyConfig.getConfiguredProxy();
        if (saved != null) {
            hostInput.setText(saved.host);
            portInput.setText(String.valueOf(saved.port));
            if (saved.username != null) userInput.setText(saved.username);
            if (saved.password != null) passInput.setText(saved.password);
        } else {
            String raw = ProxyConfig.getConfiguredUrl();
            if (raw != null && !raw.isEmpty()) hostInput.setText(raw);
            portInput.setText("443");
        }

        TextView status = new TextView(activity);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        status.setTextColor(themeColor(activity, android.R.attr.textColorSecondary, 0xFFBBBBBB));
        status.setPadding(0, gap, 0, gap);
        status.setText(statusText());
        content.addView(status, rowParams(gap));

        TextView help = new TextView(activity);
        help.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        help.setTextColor(themeColor(activity, android.R.attr.textColorSecondary, 0xFFBBBBBB));
        help.setText("Only Twitch playback-token and HLS playlist requests use this proxy. "
                + "Video CDN segments remain direct. Disable the proxy temporarily for "
                + "subscriber-only streams.");
        content.addView(help, rowParams(gap));

        LinearLayout actions = new LinearLayout(activity);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        actions.setPadding(side, gap, side, gap);
        Button test = new Button(activity);
        test.setText("Test");
        Button save = new Button(activity);
        save.setText("Save");
        actions.addView(test);
        actions.addView(save);
        page.addView(actions, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        test.setOnClickListener(v -> {
            final String candidate;
            try {
                candidate = ProxyConfig.buildHttpsProxyUrl(hostInput.getText().toString(),
                        portInput.getText().toString(), userInput.getText().toString(),
                        passInput.getText().toString());
            } catch (IllegalArgumentException e) {
                status.setText("Error: " + e.getMessage());
                return;
            }
            test.setEnabled(false);
            status.setText("Testing TLS + CONNECT tunnel to usher.ttvnw.net…");
            Thread worker = new Thread(() -> {
                String result = HttpsProxyTlsHelper.runSelfTest(candidate);
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing() && !activity.isDestroyed()) {
                        test.setEnabled(true);
                        status.setText(result);
                    }
                });
            }, "morphe-proxy-test");
            worker.setDaemon(true);
            worker.start();
        });

        save.setOnClickListener(v -> {
            try {
                String candidate = ProxyConfig.buildHttpsProxyUrl(hostInput.getText().toString(),
                        portInput.getText().toString(), userInput.getText().toString(),
                        passInput.getText().toString());
                ProxyConfig.saveSettings(enable.isChecked(), candidate);
                Toast.makeText(activity, ProxyConfig.isActive()
                        ? "HTTPS proxy enabled" : "HTTPS proxy disabled", Toast.LENGTH_SHORT).show();
                activity.onBackPressed();
            } catch (IllegalArgumentException | IllegalStateException e) {
                status.setText("Error: " + e.getMessage());
            }
        });
        return page;
    }

    private static void open(Object twitchCallback) {
        Host host = findHost(twitchCallback);
        try {
            Method routerGetter = findNoArgMethod(host.fragment.getClass(), "L");
            Object router = routerGetter.invoke(host.fragment);
            Object navigator = null;
            for (Class<?> type = router.getClass(); type != null && navigator == null;
                    type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    field.setAccessible(true);
                    Object value = field.get(router);
                    if (value != null && findDestinationMethod(value.getClass()) != null) {
                        navigator = value;
                        break;
                    }
                }
            }
            if (navigator == null) throw new IllegalStateException("Twitch settings navigator not found");

            ClassLoader loader = twitchCallback.getClass().getClassLoader();
            Class<?> fragmentClass = Class.forName(
                    "app.dabrogost.extension.twitch.proxy.ProxySettingsPageFragment", true, loader);
            Object pageFragment = fragmentClass.getConstructor().newInstance();
            Method destination = findDestinationMethod(navigator.getClass());
            destination.setAccessible(true);
            destination.invoke(navigator, (Bundle) null, pageFragment, host.activity, "Proxy");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not open the Proxy settings page", e);
        }
    }

    private static Method findDestinationMethod(Class<?> type) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                Class<?>[] p = method.getParameterTypes();
                if (p.length == 4 && p[0] == Bundle.class
                        && p[1].getName().equals("androidx.fragment.app.m")
                        && Activity.class.isAssignableFrom(p[2]) && p[3] == String.class) {
                    return method;
                }
            }
        }
        return null;
    }

    private static Method findNoArgMethod(Class<?> type, String name) throws NoSuchMethodException {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Method method = current.getDeclaredMethod(name);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                // Continue searching the obfuscated fragment hierarchy.
            }
        }
        throw new NoSuchMethodException(name);
    }

    private static Host findHost(Object callback) {
        if (callback == null) throw new IllegalArgumentException("Twitch Settings callback is missing");
        for (Class<?> type = callback.getClass(); type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getType().isPrimitive()) continue;
                try {
                    field.setAccessible(true);
                    Object candidate = field.get(callback);
                    Activity activity = activityFrom(candidate);
                    if (activity != null) return new Host(candidate, activity);
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // Try the callback's other captured values.
                }
            }
        }
        if (callback instanceof Activity) return new Host(callback, (Activity) callback);
        throw new IllegalStateException("Twitch Settings callback did not retain its Fragment");
    }

    private static Activity activityFrom(Object candidate) {
        if (candidate == null) return null;
        if (candidate instanceof Activity) return (Activity) candidate;
        for (Class<?> type = candidate.getClass(); type != null; type = type.getSuperclass()) {
            for (String name : new String[]{"requireActivity", "getActivity"}) {
                try {
                    Method method = type.getDeclaredMethod(name);
                    if (method.getParameterTypes().length == 0
                            && Activity.class.isAssignableFrom(method.getReturnType())) {
                        method.setAccessible(true);
                        Object activity = method.invoke(candidate);
                        if (activity instanceof Activity) return (Activity) activity;
                    }
                } catch (NoSuchMethodException ignored) {
                    // Continue through base fragment classes.
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // This field is not the active Twitch Fragment.
                }
            }
        }
        return null;
    }

    private static Class<?> findComposeCallbackType(Class<?> callbackClass) {
        for (Class<?> type = callbackClass; type != null; type = type.getSuperclass()) {
            for (Class<?> callbackType : type.getInterfaces()) {
                for (Method method : callbackType.getMethods()) {
                    if ("invoke".equals(method.getName()) && method.getParameterTypes().length == 0
                            && method.getReturnType() == Object.class) return callbackType;
                }
            }
        }
        throw new IllegalStateException("Could not identify Twitch's Compose click callback type");
    }

    private static Object kotlinUnit(ClassLoader loader) {
        try {
            return Class.forName("kotlin.Unit", false, loader).getField("INSTANCE").get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not return Kotlin Unit from Settings callback", e);
        }
    }

    private static void label(LinearLayout parent, Context context, String text, int top) {
        TextView label = new TextView(context);
        label.setText(text);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        label.setTextColor(themeColor(context, android.R.attr.textColorSecondary, 0xFFBBBBBB));
        label.setPadding(0, top, 0, 0);
        parent.addView(label, rowParams(0));
    }

    private static EditText field(Context context, String hint, int inputType) {
        EditText input = new EditText(context);
        input.setHint(hint);
        input.setInputType(inputType);
        input.setSingleLine(true);
        return input;
    }

    private static String statusText() {
        ProxyConfig.ParsedProxy active = ProxyConfig.getActiveProxy();
        return active != null ? "Active: " + active.maskedDescription()
                : "Status: Disabled (direct connection)";
    }

    private static LinearLayout.LayoutParams rowParams(int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = bottom;
        return params;
    }

    private static int themeColor(Context context, int attr, int fallback) {
        TypedValue value = new TypedValue();
        return context.getTheme().resolveAttribute(attr, value, true) && value.resourceId != 0
                ? context.getColor(value.resourceId) : fallback;
    }

    private static int dp(Context context, int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics()));
    }

    private static final class Host {
        final Object fragment;
        final Activity activity;
        Host(Object fragment, Activity activity) {
            this.fragment = fragment;
            this.activity = activity;
        }
    }
}
