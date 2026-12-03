# Azin VPN | آذین — 1.0.0 source release candidate

Integrated source for phases 1–6. Kotlin / Compose / Material 3 / Hilt / Room / DataStore / WorkManager; sing-box v1.12.0 (libbox); GPL-3.0. Android package `org.azin.vpn` (`org.azin.vpn.debug` for debug). minSdk 24, compileSdk and targetSdk 35 as originally requested.

**Status: release candidate, not an Android-build-verified production release.** The local environment had Kotlin/JDK but lacked Android SDK, Gradle and dependency access. The native AAR and font binaries are obtained/built by the scripts; no APK, AAB, Gradle wrapper JAR or font binary is included. CI definitions are provided, but no GitHub run or device test was executed. See `docs/release-audit.md` and `docs/verification.txt` before distributing.

## Build through GitHub Actions (recommended)

1. Create your own repository on GitHub (private during testing). Extract the entire ZIP into its root, including the hidden `.github` directory. Commit/push the source; do not commit private keys or actual VPN profiles.
2. Open **Actions → Azin VPN Android CI → Run workflow** (pushes also trigger CI). The workflow installs SDK 35, JDK 17, NDK r28, Gradle 8.11.1 and Go; builds libbox from its pinned upstream tag and fetches pinned Vazirmatn fonts.
3. When the run has passed, download `AzinVPN-1.0.0-debug` from Artifacts. Extract the artifact and install `app-universal-debug.apk` (or select your matching ABI APK). Verify SHA256SUMS.txt. The debug application ID and signing key differ from production. CI also produces unsigned release APKs/AAB for review, not for direct installation.
4. If the run fails, inspect the failed step and verification-reports artifact. Do not ignore a compiler, lint, test, signing or native alignment failure.

### Signed distribution

Use **Azin signed distribution build** only from a reviewed trusted branch; protect the `release` environment and restrict who can run it. Set environment secrets `AZIN_KEYSTORE_B64` (base64 of your own JKS), `AZIN_STORE_PASSWORD`, `AZIN_KEY_ALIAS`, `AZIN_KEY_PASSWORD`. The separate manual workflow decodes the key only to runner temporary storage, builds and signs APK/AAB, verifies APK signatures, checks native alignment, and uploads a checksummed artifact. Do not put keys in the repository. Keep an offline backup of the signing key. Never sign PR code. Do not publish a release until device tests pass. GitHub artifacts are not GitHub Releases; manually publish verified assets under a stable semver tag (e.g. v1.0.0) if desired and configure `owner/repo` in app settings for release checks. No silent APK installation.

### Local build on Linux / WSL

Install JDK 17, Go 1.24.5, Android SDK 35 / build-tools 35.0.0 / NDK 28.2.13676358, git, make, curl, unzip, Python 3 and Gradle 8.11.1. Set Android SDK environment variables:

```bash
export ANDROID_HOME=/path/to/android-sdk
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.2.13676358"
bash scripts/build-core.sh
bash scripts/fetch-fonts.sh
gradle wrapper --gradle-version 8.11.1 --distribution-type bin
./gradlew :domain:test :data:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease :app:bundleRelease
bash scripts/check-apks.sh app/build/outputs/apk/debug/*.apk app/build/outputs/apk/release/*.apk
```

Optional offline pure Kotlin tests (requires kotlinc): `bash scripts/smoke.sh`. Tests that use serialization, Room or Android APIs require Gradle dependencies.

## Use

Import a link / QR / subscription; select a server and grant the standard VPN consent. Iran bypass and banking-app exclusions are enabled by default. Change settings while disconnected. Test all servers while disconnected (actual HTTPS via one authenticated loopback-only proxy per profile; the phone is **not** protected by a VPN during this batch). On Android 10+ the batch is rejected in Always-on mode. Choose the fastest tested server, then connect. Add the Azin tile from Android's Quick Settings editor. Configure Always-on in Android VPN settings after selecting a working server. Restore occurs after the credential-protected storage is accessible, not before first unlock. Use Android's system notification/app settings and battery optimization settings as needed; Azin does not automatically request broad battery exemptions.

## Network and privacy limitations

- Android lockdown (`Block connections without VPN`) blocks excluded apps, including banking apps. Without lockdown, traffic may use the physical network during tunnel shutdown, reconnection or process death. This is not a custom kill switch.
- Direct traffic uses the actual local ISP, not an Iranian exit IP abroad; bank app integrity/root/VPN detection cannot be guaranteed or bypassed. Package IDs are an editable initial catalog, not a fully validated directory. SMS permission is not requested.
- The physical DNS and endpoint-bootstrap exceptions are intentional; custom encrypted DNS apps and excluded apps are not covered by the tunnel DNS policy. DNS diagnostics observe a resolver and HTTP reachability, not exhaustive leak prevention.
- Remote Iran rule sets refresh when the core is running, through the proxy; first use depends on rule availability; background updates while disconnected are not implemented. VPN consent, native startup and reload behavior need real device testing.
- The engine is intentionally pinned to 1.12.0 for API compatibility, not asserted to be current or free from vulnerabilities. Review upstream releases/security advisories before public use.
- The repository contains source, not a guaranteed Play-ready build. Android API 35 is retained per original requirement; the current Google Play new app/update requirement is API 36. Upgrade the toolchain and target SDK, run behavioral testing, satisfy VPN declaration/data safety requirements, and verify 16 KiB native alignment before submission.

## Licensing

The app source is GPL-3.0; upstream sing-box source at https://github.com/SagerNet/sing-box/tree/v1.12.0 is built by `scripts/build-core.sh`; retain exact resolved revision and required corresponding source when redistributing binaries. Vazirmatn v33.003 is OFL (license downloaded by `scripts/fetch-fonts.sh`). See LICENSE. No analytics, account system or advertising SDK is included. Network requests include subscription endpoints, configured DNS, rule-set GitHub endpoints, release checker and explicitly triggered diagnostics / latency test destinations; these parties may receive ordinary network metadata. Draft privacy disclosure in `docs/privacy-disclosure.md` must be reviewed by the publisher before submission.
