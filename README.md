# Twitch Proxy Patches

A [Morphe](https://morphe.software/) patch bundle for Twitch Android. It provides TTV LOL-style split-tunnel proxy routing (HTTPS, HTTP, SOCKS5/SOCKS5h, and SOCKS4/SOCKS4a), an AMOLED black theme, and Home/chat/player cleanup patches.

**Supported package:** `tv.twitch.android.app`  
**Suggested APK:** Twitch 32.3.0 (`3203006`) — also compatible with Twitch 32.1.0 (`3201006`).

## Included patches

### Proxy & Theme
- **Twitch Proxy** — Adds **Twitch Settings → Proxy**, routes Twitch playback-token, ad-edge/geo decision, and HLS playlist requests through a user-provided HTTPS, HTTP, SOCKS5/SOCKS5h, or SOCKS4/SOCKS4a proxy while keeping normal authenticated GQL, chat WebSockets, and video CDN segments direct, strips OAuth from playback-token requests, and encrypts saved credentials with Android Keystore.
- **Fix stream options when proxied** — Hides the false "You're logged out!" prompt and unplayable logged-in-only resolutions in the stream options menu when the Twitch proxy is active.
- **Show proxy status on player overlay** — Displays a passive proxy connection status pill on the player controls overlay using real proxied playback traffic with zero extra pings or requests.
- **Twitch AMOLED Black** — Replaces Twitch's dark gray base and elevated surfaces (native + React Native) with pure `#000000`.

### Home & Navigation
- **Hide banners** — Hides non-video banner elements from feeds and streams.
- **Hide Stories** — Hides the Stories shelf on Home/Following and disables Stories avatar rings.
- **Hide Recaps** — Hides the Recaps section from the Home screen.
- **Hide Go Ad-Free popup** — Prevents Twitch's Go Ad-Free / Turbo startup upsell dialog from appearing.
- **Hide Go Ad-Free / Turbo in Following** — Hides the Go Ad-Free / Turbo upsell button from the Following feed.
- **Hide Continue Watching** — Hides the Continue Watching section from the Following feed.
- **Hide Offline Channels** — Hides Offline Channels from the Following feed and Following drawer.

### Appearance & Cleanup
- **Third-party emotes** — Adds 7TV, BetterTTV (BTTV), and FrankerFaceZ (FFZ) emotes in chat with animated GIF playback, zero-width overlay compositing, Emote Picker tabs, `:emote` autocomplete, native Emote Card tap-to-preview, memory/disk image caching, and **Twitch Settings → Third-Party Emotes** controls.
- **Hide Subscribe / Gift Sub / Bits controls above chat** — Hides Subscribe, Gift a Sub, Upgrade Sub, and Bits buttons above chat while keeping Follow and Notification controls.
- **Hide Bits button** — Hides the Bits / Cheer button from portrait and landscape chat input bars.
- **Hide gift leaderboard** — Hides the Gift Subs and Bits leaderboard above chat.
- **Hide Hype Train in chat** — Hides Hype Train banners and overlays in chat.
- **Hide subscription and promotion banners** — Hides subscription, promotional, social gift sub, and post-ad Turbo upsell banners.
- **Hide Twitch Turbo in Settings** — Hides the Twitch Turbo section from the Settings page.
- **Disable supported link disclaimer** — Opens external links directly without showing Twitch's external-link disclaimer dialog.

### Player Controls
- **Hide Create Clip button** — Hides the Create Clip button from live and VOD player overlays.
- **Hide Cast button** — Hides the Cast button from live and VOD player overlays.
- **Hide Live Share button** — Hides the Share button from the live player overlay.
- **Show proxy status on player overlay**
- **Show badge when proxy is disabled (`show-when-disabled`, default: `true`)** — Displays a muted `Proxy Off` pill on the player overlay when the Twitch proxy is disabled in Settings.

**Hide stream extensions** — Hides Twitch stream extensions with individual toggles for extension icons, panels, and video overlays.

The proxy is off until configured and enabled. It supports `https://`, `http://`, `socks5://`, `socks5h://`, `socks4a://`, and `socks4://` proxies (with authentication and remote DNS for SOCKS5/SOCKS5h and SOCKS4a).

## Installation

### Add to Morphe Manager

[**Add Twitch Proxy Patches to Morphe Manager (one-click install)**](https://morphe.software/add-source?github=Dabrogost/Twitch-Proxy-Patches)

Or copy this source URL into **Morphe Manager → Sources → + → Remote**:

```text
https://github.com/Dabrogost/Twitch-Proxy-Patches
```

This repository is private, so Morphe Manager may not be able to fetch it as a remote source. Download a `.mpp` from GitHub Releases and add it through Morphe Manager's local source picker.

### Apply the patch

1. Obtain an unmodified Twitch APKM matching the supported package and version.
2. Build the `.mpp` bundle below, or download it from a successful GitHub Actions run.
3. In Morphe tooling, apply **Twitch Proxy** to the APKM and build the patched app.
4. Install the patched app, open **Settings → Proxy**, select your protocol and enter your proxy details (or paste a full proxy URL), and use **Test** before saving.

This repository provides patch source and `.mpp` bundles. It does not distribute a patched Twitch APK. Run **Publish Twitch Proxy Patches** from GitHub Actions to build a versioned release and update Morphe's source metadata.

### Patch options

**Twitch Proxy**
- **Default proxy URL (`proxy-url`)** — Optional `https://`, `http://`, `socks5://`, `socks5h://`, `socks4a://`, or `socks4://` URL used to prefill the Proxy page. Leave credentials out of this build-time option; configure them on the Proxy page, where the saved password is encrypted with Android Keystore.
- **Enable proxy by default (`enabled-by-default`)** — Starts the proxy enabled when a valid default URL is supplied. Otherwise, configure and enable it in Twitch Settings.

**Show proxy status on player overlay**
- **Show badge when proxy is disabled (`show-when-disabled`, default: `true`)** — Displays a muted `Proxy Off` pill on the player overlay when the Twitch proxy is disabled in Settings.

**Hide stream extensions**
- **Hide extension icons (`hide-icons`, default: `true`)** — Hides extension icon buttons in chat and leaderboard headers.
- **Hide extension panels (`hide-panels`, default: `true`)** — Hides extension panels in the theatre pager and vertical theatre.
- **Hide video overlay extensions (`hide-video-overlays`, default: `true`)** — Hides video overlay and component extensions rendered over the stream player.

## Build from source

Requirements:

- JDK 17
- Android SDK platform 36
- Android SDK build-tools 36.0.0

Linux or macOS:

```sh
./gradlew :patches:buildAndroid
```

Windows:

```powershell
.\gradlew.bat :patches:buildAndroid
```

## Limitations

- Twitch Android 32.3.0 (`3203006`) and 32.1.0 (`3201006`) are currently supported. A Twitch app update may require new patch compatibility work.
- Only the listed playback-token, ad-edge/geo decision, and playlist hosts use the proxy. Normal authenticated GQL, chat WebSockets, and video CDN segments remain direct.
- HTTP/HTTPS proxies must support HTTP `CONNECT` tunneling to Twitch's playback and playlist hosts; SOCKS proxies must support TCP `CONNECT`.

Report issues in [GitHub Issues](https://github.com/Dabrogost/Twitch-Proxy-Patches/issues).

## Attribution and license

This project contains patches and tooling for the [Morphe](https://github.com/MorpheApp) ecosystem. It is independently maintained and is not affiliated with or endorsed by Morphe, Twitch, or Amazon.

Licensed under the **GNU General Public License v3.0 or later**. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
