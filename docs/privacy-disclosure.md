# Azin VPN — draft publisher privacy disclosure

For review before publication; this is a description of the current source, not a finalized legal policy.

Azin VPN uses Android's VPN service to send selected traffic via the proxy configuration selected by the user. Iranian/LAN traffic and selected excluded apps may use the physical network directly, depending on settings. Proxy operators, subscription providers, DNS services and ordinary network intermediaries may process the traffic or network metadata according to their own policies. The app does not operate a hosted VPN server, account service, analytics or advertising service.

The app stores user-selected configurations, subscription URLs, names, preferences and latency results locally. Configuration secrets and subscription URLs are encrypted using Android Keystore-backed AES-GCM; names and operational metadata are not fully encrypted at the database layer. Android backup is disabled. Local data can be removed by deleting entries or clearing app data. No SMS, contacts, location or accessibility permission is requested. Camera access is used for QR import; app package visibility supports per-app routing selection. The VPN service and foreground notification are required to maintain the tunnel; notification settings remain under user control.

When enabled, subscriptions and rule sets are refreshed from their configured endpoints. App version checks access GitHub. User-triggered tests access a Google HTTPS 204 endpoint and diagnostic Iranian/DNS endpoints. These endpoints may observe IP address and ordinary request metadata; diagnostics are not proof of no leaks. Third-party proxy servers may see destination information; transport encryption does not replace HTTPS or application-layer security. Direct paths and reconnection without Android lockdown have explicitly documented limitations.

The publisher must review actual behavior on devices, specify its identity/contact, review third-party processing and retention, ensure accurate Play Data safety declarations and obtain any required consents before releasing.
