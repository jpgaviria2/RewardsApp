# Rewards NFC Display 2.22.1 (version code 56)

- Fixes login with BTCPay Server 2.5.1 login QR codes. Modern codes stay in the URL fragment and use BTCPay's own anti-forgery-protected exchange and same-session account-confirmation page, instead of the obsolete GET login-code route.
- After scanning, confirm the displayed account and tap **Sign in with login code** in BTCPay. This is a button, not another QR scan; the optional built-in customer camera setting can remain off. The native Settings QR scanner is unchanged.
- Preserves legacy login QR/raw-code handling for older servers. No automatic fallback or replay is attempted: a modern server requires a fresh modern login QR, not an old/raw code.
- Keeps HTTPS/same-origin validation, a locally constructed Store display return target, consume-once in-memory handoff, WebView cookie continuity, no-cache login exchange and history cleanup before rewards capability checks. Process interruption requires a fresh scan; no login code is saved to preferences, Intents or saved state.
- No changes to check-in, NFC/HID, optional customer camera, payment, server routes or signing/publishing automation.

## Companion backend requirement

The complete simplified server waiting card, exact server-side Trails-handle presentation and healthy no-op polling (removal of periodic full-page refresh/green verification flashes) require the companion Bitcoin Rewards backend update. Backend deployment is not included or attested by this Android release. On the unchanged server, existing authenticated check-in and payment contracts remain supported, but legacy server text/custom templates and timed refresh remain. Installing this APK alone does not fix that server-owned refresh behavior. The `TrailsRewardsKiosk/1` user-agent is a presentation hint only, not an authorization credential.

## Distribution and acceptance

Stable GitHub distribution with Zapstore main-channel metadata is intended; metadata does not prove Zapstore publication. Source approval, deterministic CI, protected production signing, GitHub publication, companion backend deployment and physical acceptance are distinct stages. Native device layout/accessibility, signed upgrade, physical HID/NFC/optional camera and production check-in/payment acceptance require separate hands-on confirmation. No automated production transaction, install, backend deployment or Zapstore publication is performed by this release worker.
