# Twitch Proxy Patches

A [Morphe](https://morphe.software/) patch bundle for Twitch Android. It adds a dedicated **Proxy** page to Twitch Settings and provides TTV LOL-style routing through a user-provided HTTPS proxy.

**Supported package:** `tv.twitch.android.app`  
**Suggested APK:** Twitch 32.1.0 (`3201006`) — the currently supported target.

## Features

- Configure and test an HTTPS proxy from **Twitch Settings → Proxy**.
- Route Twitch playback-token and HLS playlist requests through the configured proxy.
- Keep video CDN segments and unrelated app traffic on their normal network route.
- Mask the password in the settings field and encrypt saved proxy credentials with Android Keystore.
- Remove the OAuth authorization header from the marked playback-token requests while retaining Twitch's other request headers.

The proxy is off until configured and enabled. It supports HTTPS proxies; SOCKS and plain HTTP proxies are not supported.

## Installation

### Add to Morphe Manager

[**Add Twitch Proxy Patches to Morphe Manager (one-click install)**](https://morphe.software/add-source?github=Dabrogost/Twitch-Proxy-Patches)

Or copy this source URL into **Morphe Manager → Sources → + → Remote**:

```text
https://github.com/Dabrogost/Twitch-Proxy-Patches
```

Remote source installation is not available yet: this repository is private and does not publish Morphe's `patches-bundle.json` metadata. For now, download the `.mpp` from a successful GitHub Actions run and add it through Morphe Manager's local source picker.

### Apply the patch

1. Obtain an unmodified Twitch APKM matching the supported package and version.
2. Build the `.mpp` bundle below, or download it from a successful GitHub Actions run.
3. In Morphe tooling, apply **Twitch HTTPS Proxy** to the APKM and build the patched app.
4. Install the patched app, open **Settings → Proxy**, enter your HTTPS proxy details, and use **Test** before saving.

This repository provides patch source and `.mpp` bundles. It does not distribute a patched Twitch APK. The current GitHub workflow uploads the bundle as an Actions artifact; it does not publish a GitHub Release or a Morphe Manager remote source.

### Patch options

- **Default HTTPS proxy URL (`proxy-url`)** — Optional `https://host[:port]` value used to prefill the Proxy page. Leave credentials out of this build-time option; configure them on the Proxy page, where the saved password is encrypted with Android Keystore.
- **Enable HTTPS proxy by default (`enabled-by-default`)** — Starts the proxy enabled when a valid default URL is supplied. Otherwise, configure and enable it in Twitch Settings.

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

The bundle is written to `patches/build/libs/`. This repository includes its Twitch patch and extension sources; a Morphe source checkout is not required. The build plugin and patcher libraries are resolved from Morphe's GitHub Packages registry. Local builds need registry read access. GitHub Actions uses its `GITHUB_TOKEN` with `packages: read`; the Morphe package must allow this repository's workflow access.

## Limitations

- Only Twitch Android 32.1.0 (`3201006`) is currently supported. A Twitch app update may require new patch compatibility work.
- Only the listed playback-token and playlist hosts use the proxy. Video CDN segments remain direct.
- The proxy must support HTTPS CONNECT tunneling to Twitch's playback and playlist hosts.

Report issues in [GitHub Issues](https://github.com/Dabrogost/Twitch-Proxy-Patches/issues).

## Attribution and license

This project contains patches and tooling for the [Morphe](https://github.com/MorpheApp) ecosystem. It is independently maintained and is not affiliated with or endorsed by Morphe, Twitch, or Amazon.

Licensed under the **GNU General Public License v3.0 or later**. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
