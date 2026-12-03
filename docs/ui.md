# Phase 4 — presentation layer

## Scope
- Home: connection state from VpnService, permission flow, real elapsed time, HTTPS reachability indicator, selected server card, animated power control, haptics, two traffic lines, session totals. Native stats use libbox v1.12.0 command status via a private Unix socket, one-second intervals; null displayed as unavailable rather than a fabricated measurement. Statistics cover core-tracked traffic (direct and proxied), not excluded Android apps or all device traffic. Session totals reset when the core reconnects.
- Servers: search by name/protocol, favorite, manual/subscription group filtering, latency/name ordering, select the best previously tested server, manual deletion with confirmation, import link / explicit clipboard paste / QR scan / manual fields for all five protocols. QR uses ZXing embedded 4.3.0. Server flags are extracted from supplied labels, not IP geolocation. A globe is shown when a flag is unavailable. Latency is measured only for the connected profile by existing HTTPS probe. Unconnected multi-server testing and automatic pre-connect benchmark remain open.
- Subscriptions: add/edit (blank replacement URL preserves existing), delete with confirmation, refresh one/all, usage, remaining bytes, expiry, server count, timestamps, error/partial status. All use repository operations and real data.
- Settings: theme (system/light/dark), app locale (system/fa/en via AppCompat), refresh on app launch, adjustable periodic refresh, read-only routing summary. Detailed DNS, per-app routing controls, diagnostics and app update checker are Phase 5, not inactive switches.
- Three-step onboarding, persisted completion/selected profile/theme in DataStore. Compact bottom navigation, navigation rail at 700dp, scrollable content with maximum width, Persian and English resources, RTL from configuration, LTR inputs for network addresses/credentials. Actual typography uses local Vazirmatn regular/medium/bold assets. `scripts/fetch-fonts.sh` fetches the pinned OFL release at build time (not at runtime). No font files included in this archive. Global FLAG_SECURE prevents screenshots/recents preview of app content; this is intentional, including during ordinary browsing. Raw links and URLs are masked and not placed in saved instance state. Camera UI is supplied by ZXing; its built-in camera/permission messages may follow library/system locale rather than Azin translations.

## Build
JDK 17, Gradle 8.11.1, SDK 35, NDK 28.2.13676358, Go as documented. Run core script and font script, then `gradle :domain:test :data:testDebugUnitTest :app:lintDebug :app:assembleDebug`. CI includes both scripts. No wrapper binary or native AAR included. Source-only, not a Play-ready build.

## Test on device
1. First launch shows onboarding; skip/complete survives restart; switch app locale, theme and OS theme; test API 24/35 and 320dp / landscape / tablet; TalkBack, 200% font, RTL.
2. Import each supported protocol, malformed links, QR cancel/denial, blank clipboard, manual IPv6 host, percent-encoded credentials; verify only encrypted raw configs are stored. No credential appears in UI logs.
3. Create two subscriptions, edit name and URL, refresh, delete, restart; test failures and partial responses, quota values and expiry. Check WorkManager scheduling.
4. Select profile, deny/accept VPN permission, connect, check real HTTPS probe, status stream and totals against transferred traffic; disconnect, switch networks, repeat. Verify counters reset on reconnect and do not claim excluded apps are counted.
5. Iran routing and real banking apps need a suitable underlying Iranian network and actual profile; execute Phase 3 tunnel checklist. No bypass/detection guarantees. Always-on/lockdown and full package list remain unfinished.

## Unverified items
Android compilation, generated gomobile API signatures, font download, QR camera, rendering, accessibility, traffic counters, Iran banking behavior and runtime are not verified in the authoring environment. Static source checks are not a substitute for these tests.
