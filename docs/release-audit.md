# Phase 6 audit and release gates

This audit is a source review and limited local validation, not an independent security audit or Android build report.

## Changes from phase 5

- Service previously rejected system-start/null intents. Added restart path using saved profile ID, standard VPN consent and foreground notification; enabled Always-on metadata. Profile deletion/failure is reported, not silently switched to another profile. Credential storage is unavailable before first unlock.
- Network change callback previously noticed DNS differences only. Detect physical Network identity changes as well; guard queued reconnects with generation IDs; bounded exponential retry (2, 4, 8, 16, 32 seconds) on startup failure. User stop prevents retry. Native start/stop may take time and requires device validation.
- Active probe was blocking service command handling. Moved probe to cancellable coroutine and protect against stale state update. Diagnostics uses a nullable state cast to avoid race crash.
- Added Quick Settings tile and a non-exported consent activity; Android 14+ uses immutable PendingIntent, older API uses Intent. Tile does not bypass permission.
- Added sequential all-server proxy-only tests when VPN is off: no TUN, authenticated loopback, actual HTTPS 204, 10s call timeout; persist nullable delay, never fabricate delay. Native setup can take longer. Stop checked between tests. Batch is blocked in Always-on mode when Android exposes the API (29+). The best-server selector uses existing measured delays; no background automatic switch to an unknown profile.
- Added Android VPN settings, battery optimization and app permissions settings navigation; no blanket exemption permission. Android 13+ notification permission can be enabled in app settings; no automatic permission grant.
- Added four ABI APK splits and universal APK, release AAB, R8 retention of Go bindings, debug and manual signed build workflows, ELF/zip alignment and signature checks and checksum artifacts. Android 35 retained on purpose; publication needs target 36 migration and review.
- Updated app version to 1.0.0 (code 6), subscription User-Agent, and bilingual resources. Preserved original GPL and module structure.

## Required release checklist (not yet run)

- Run both build workflows on trusted commits; resolve errors; check R8 release APK and debug APK installation. Validate AAR/Go JNI bindings against generated `classes.jar`, 16 KiB 64-bit ELF alignment and ZIP alignment. Verify Android 7 (API 24), 10, 13, 14, 15, and current Android on arm64, plus x86_64 emulator. Test 16 KiB device/emulator.
- Import all 5 protocols with known authorized test servers; validate TLS, Reality, WS, gRPC and Hysteria2. Compare TLS fragment enabled/disabled where supported; malformed and invalid TLS options must fail, not silently weaken security.
- Confirm session state, foreground notification and stop, process death/restore, phone lock and reboot/first unlock, Always-on on/off, VPN revocation, stale/removed selected server, airplane mode, Wi-Fi to cellular (including identical DNS), IPv6, failed network, reconnection and repeated taps. Compare no-lockdown vs lockdown behavior using packet capture on controlled network; do not claim fail-closed without system lockdown.
- Run all-server test with test servers of every protocol while disconnected; verify progress, stop, no TUN creation, loopback auth, no proxy fallback, failed entries null, selection by measured delay, no cross-test leakage. Test tile connect/stop/consent on API 24 and API 34+.
- Confirm DIRECT for .ir, Iranian geosite/geoip and LAN; PROXY foreign destinations. Verify DNS A/AAAA UDP/TCP, DoH through proxy, local .ir resolution, bootstrapping, Android Private DNS, rule cache reuse and first-download failure. Capture packets to verify intended direct exceptions and absence of unexpected DNS egress. Test banks individually with official installed variants and normal SMS OTP on an authorized device; never capture credentials. Lockdown and banking bypass are conflicting requirements.
- Verify Room integrity, migration on upgrade from 0.5.0, encryption failure after keystore loss, subscription partial/invalid responses, offline schedule, permissions, background work, RTL/Persian strings, camera and font size, TalkBack, tablet, battery and memory profiling. Test repeated service startup for leaked FDs or coroutines.
- Review dependency CVEs and newer sing-box versions; pin third-party CI actions to reviewed immutable SHAs for public release; verify upstream tag/commit and distribution licenses. Keep matching source and notices with GPL binary distribution. No release without appropriate privacy policy, VPN service declaration, target API 36 migration, Play data safety and foreground service review.

## Sources for implementation
- Android VPN lifecycle: https://developer.android.com/develop/connectivity/vpn
- Quick Settings tile: https://developer.android.com/reference/android/service/quicksettings/TileService
- 16 KiB native alignment: https://developer.android.com/guide/practices/page-sizes
- Google Play target API: https://developer.android.com/google/play/requirements/target-sdk
- Pinned libbox platform/service API: https://github.com/SagerNet/sing-box/tree/v1.12.0/experimental/libbox
