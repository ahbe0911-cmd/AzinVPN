# Phase 5 — network settings, per-app exceptions and diagnostics

## Scope and operation

Settings are persisted in DataStore. Disconnect before modifying them; the service takes a fresh snapshot at connection time. Iran mode is the default: `.ir`, the Iranian domain rule set and Iranian IP rule set route DIRECT, others PROXY; LAN is a separate switch. Global mode disables the Iran domain/IP rules but does not override the independent app and LAN exclusions. Disable both switches and clear custom exclusions for all-proxy mode. The service uses Android's `VpnService.Builder.addDisallowedApplication` for packages, not application-level DNS filtering or manipulation of bank integrity checks. Only installed/visible packages are applied at establish time; reconnect after installation or changes. App selector shows visible launcher apps plus the editable catalog; exact package IDs may be entered manually. No QUERY_ALL_PACKAGES, SMS or root permission is requested. Package names are not cryptographic proof of app identity.

Foreign DNS defaults to Cloudflare DoH via proxy, with Google and Quad9 alternatives; Iranian domains and proxy bootstrap use the physical network DNS in Iran mode (bootstrap uses local DNS in either mode). App exclusions bypass DNS filtering as well. Local DNS can be plain UDP; Private DNS and application-specific DoH, split routes, DNS rebinding and IP-based classification require device testing. No foreign-DNS fallback to direct is configured. TLS fragmentation is off by default and only applies to supported ordinary TLS over TCP, not Reality, Hysteria2/QUIC or explicit uTLS. The upstream engine remains pinned to v1.12.0. Remote rule sets update every 24h while the core runs, not while disconnected. First connection needs access to rule downloads over the proxy; no offline seed is bundled. Native cache behavior is not verified here.

## Catalog provenance

`IranianApps.kt` includes 26 candidate exact package identifiers (including multiple versions/variants of some apps), not all Iranian banks. Known historical public records include:

- Mellat `com.pmb.mobile`: https://certfa.com/lab/android-app/sha1/ac3de59d8148b5b8e0c7103a1dfadf944232e1ac/
- BMI Baam `ir.bmi.bam.nativeweb`: https://certfa.com/lab/android-app/sha1/60ea9211ccde6e8c56f3de79bfd06f03366f6d34/
- Saderat `com.isc.bsinew`: https://certfa.com/lab/android-app/sha1/d4acb2de66c466dae29fe5b9dcee6df7a0d34751/
- Sepah `mob.banking.android.sepah`: https://certfa.com/lab/android-app/sha1/e789bf67a3c79082fcb5cb80cec84a0df9698b2b/
- Pasargad `mob.banking.android.pasargad`: https://certfa.com/lab/android-app/sha1/73fc0ba565ccdaea3d4cd13c1a4fbf28e71b19b1/
- AP `com.sibche.aspardproject.app`: https://certfa.com/lab/android-app/sha1/cb50b2a8cba91045f06ecab0c61440b1fa683bce/
- Hamrah Card `com.adpdigital.mbs.ayande`: https://appinfobus.com/detail/com.adpdigital.mbs.ayande

Other entries are initial candidates, not independently verified against current signed APKs. Verify with official distributor and installed package manager before release. The catalog is not a security whitelist for app authenticity. No guarantee of bank compatibility, OTP, regional access or root/VPN integrity outcomes. Direct traffic from outside Iran will not acquire an Iranian IP; Android lockdown may block excluded apps. Do not circumvent bank integrity controls.

## Diagnostics and privacy

On explicit request while connected, perform HEAD HTTPS to www.bankmellat.ir through the physical network and the VPN network separately, a 204 HTTPS test through the authenticated proxy, and a DNS TXT resolver observation (o-o.myaddr.l.google.com) through the TUN DNS peer. HTTP response shows reachability, not verified route or login success. Resolver result is observational, not a proof of zero leaks; missing data is reported as unknown. The external dnsleaktest.com link is optional. These sites receive normal connection metadata, no credentials. Test using packet capture on a controlled Wi-Fi gateway, including IPv6, DNS/DoH, airplane mode and Wi-Fi-to-cellular transitions.

## Release updates

Enter the actual trusted public GitHub repository as owner/repo. No repository has been supplied or invented. WorkManager checks every 24h if enabled and configured; manual check also available. Latest stable GitHub Releases endpoint; accepts numeric x.y.z or vx.y.z versions only; no install or binary download. HTTPS, bounded response, no redirects. Official release URL opens in the browser. Do not install an APK unless publisher and signing certificate are verified. Play distribution must use Play-managed updates rather than sideloaded APK updates.

References: https://developer.android.com/reference/android/net/VpnService.Builder ; https://sing-box.sagernet.org/configuration/shared/tls/ ; https://docs.github.com/en/rest/releases/releases ; https://github.com/Chocolate4U/Iran-sing-box-rules

## Remaining release gates

Full Android build (including Hilt, Room and Compose), native AAR compatibility, real routing and app exclusion, diagnostics and WorkManager runs have not been tested. Always-on, tile, ABI splits, foreground/notification reliability, real all-server latency testing, comprehensive banking catalog verification and release hardening remain outstanding. See verification.txt. No APK, font binaries, or native AAR included.
