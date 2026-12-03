# Architecture

```mermaid
flowchart TD
  UI[Compose screens] --> VM[Hilt ViewModels / StateFlow]
  VM --> D[Domain models and use cases]
  DATA[Data repositories] --> D
  DATA --> ROOM[Room / encrypted config envelopes]
  DATA --> DS[DataStore preferences]
  DATA --> NET[OkHttp / subscription endpoints]
  WORK[WorkManager] --> DATA
  VPN[Foreground VpnService / lifecycle coordinator] --> D
  VPN --> CORE[libbox / integrated TUN stack]
  CORE --> DIRECT[Protected direct sockets]
  CORE --> PROXY[Protected proxy sockets]
  APP[Application composition root] --> UI
  APP --> DATA
  APP --> VPN
```

Arrows indicate dependencies/control, not all packet flows. Only :app and :domain exist in phase 1. Phase 2 introduces :data (Android library), phase 3 :tunnel (Android library). The app composition root binds domain ports to implementations using Hilt; data and tunnel do not depend on UI. Avoid extra process boundaries until lifecycle/recovery is tested. Native APIs isolated within :tunnel.

## Routing and DNS acceptance contract (phase 3/5)

- Default Iran-bypass mode: explicitly excluded app UIDs never enter TUN. For captured traffic, intercept DNS, optionally classify LAN as direct, route .ir and geosite-ir / geoip-ir as direct, then send unmatched traffic through the selected proxy. Handle conflicting domain/IP evidence deliberately and cover IPv6. Unknown/missing regional rules must not silently route all traffic direct. If trusted initial rules are absent, do not claim Iran-aware mode is operational.
- Local DNS for classified Iranian domains uses underlying Android network/system resolver; foreign DNS uses DoH with an explicit proxy detour, not an unrestricted direct fallback. Bootstrap resolution of proxy hostnames is a separately documented exception; prefer provisioned IPs or explicitly chosen bootstrap resolution. Prevent DNS recursion by protecting underlying sockets. DNS queries by excluded apps and custom application DoH cannot be guaranteed to follow the VPN DNS policy. No interception of banking TLS or spoofing device integrity.
- System lockdown (block connections without VPN) can make excluded apps unavailable; show the conflict and explain user-controlled options. No ability to override Android lockdown, geolocation restrictions, root/device integrity checks or app VPN detection. Direct means user's actual network, not an Iranian exit IP. OTP delivery cannot be guaranteed; VPN generally does not affect cellular SMS transport, but delivery and app verification are external.
- Rules: https://github.com/Chocolate4U/Iran-sing-box-rules ; use pinned versioned assets and trusted digests, validate both sets, atomic activation/rollback, bounded downloads. Initial bundled verified pair required in final client. Rule refresh never replaces working files on failure. Core version and schema to be pinned and validated with actual upstream AAR/build artifacts in phase 3; do not silently substitute third-party binaries.
- Per-app list: verify package identifiers and provenance against official distribution; user can edit. Exclusions apply to entire app, not just bank requests; no global allowBypass() by default. Package visibility and Play declaration reviewed before release. LAN and bank bypass are privacy tradeoffs; display them.
- Storage: Android Keystore AES-GCM keys, unique nonce per write, versioned ciphertext envelopes stored in Room, encrypt subscription URLs/credentials as well, do not log raw URIs or configs. Keep secrets out of DataStore, backup, diagnostics and crash messages. Fail explicitly on unavailable keys.
- Connection state: explicit disconnected/connecting/connected/reconnecting/disconnecting/error states; serialize transitions, protect sockets before dialing, preserve desired state independently, cancel on user disconnect; no traffic protection claim before TUN is established. Real delay test via selected proxy and HTTPS endpoint with bounded timeout, never just TCP ping.
- WorkManager: unique periodic work with constraints/backoff, minimum 15 minutes; on-open refresh coalesced with periodic work. Subscription replacement transactional; preserve last good data and favorites. Avoid leaking auth headers across redirects. Native ABI support to be determined from verified binaries; APK splits only once native code exists.
- Google Play build: VpnService disclosure/consent, foreground-service type and declaration, package visibility policy, no self-install update flow; GitHub flavor may offer user-initiated external release download. targetSdk 35 requested; check current submission rules at release. No trackers.

## Reference projects
- https://github.com/2dust/v2rayNG — Android VPN lifecycle and profile organization.
- https://github.com/hiddify/hiddify-app — subscription metadata, auto-select and regional routing.
- https://github.com/MatsuriDayo/NekoBoxForAndroid — protocol/config separation; archived upstream, do not depend on it.
- https://apps.apple.com/us/app/streisand/id6450534064 — simple rule-based UX.
- https://github.com/SagerNet/sing-box — engine, GPL-3.0-or-later; project uses GPL-3.0-only, no reference client code copied.
- https://developer.android.com/develop/connectivity/vpn — Android lifecycle/per-app exclusions.

## Phase 2 implementation status

The data module is implemented; see `data-layer.md` for concrete interfaces and `README.md` for limits. Tunnel remains planned, not operational.
