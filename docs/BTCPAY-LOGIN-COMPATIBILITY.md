# BTCPay 2.5.1 login compatibility (2.22.1)

## Pinned primary-source contract

Reviewed public upstream files under `btcpayserver/btcpayserver`, not inferred routes:

| Version / path beneath `BTCPayServer/` | SHA-256 |
| --- | --- |
| `v2.5.1/Controllers/UIAccountController.cs` | `1c942a9723179a3b83d230d1a4314648d3cca10f2f127cfb3e1444c0328e860e` |
| `v2.5.1/Views/UIAccount/LoginCode.cshtml` | `b17433168455a4c6bbe54b8301bfbab17d754102ccf80e33e3d6218a4756ad31` |
| `v2.5.1/Views/UIAccount/LoginWithLoginCode.cshtml` | `af6426b25e72e3c6b4311722eaafd1629bc4ee1b9e5c47b2b7c68839d4e004e4` |
| `v2.4.7/Controllers/UIAccountController.cs` | `b38ab4317e05d1c28ea7e511abec32e2a6ead735c7e31d2d2a1175749b4cd164` |
| `v2.4.7/Views/UIAccount/LoginWithLoginCode.cshtml` | `d772b195ddb72591152be03147bbe9fd7be6cfff1173b898b24a1edf036490c7` |

Fetch template (substitute the version and relative path from the table):

```text
https://raw.githubusercontent.com/btcpayserver/btcpayserver/<version>/BTCPayServer/<relative-path>
```

In 2.5.1, GET `/login` ignores login codes. GET `/login/code` renders a server-owned exchange form. Its script reads `loginCode` from the fragment, removes the fragment using `history.replaceState`, and submits the form to POST `/login/code`. The controller validates anti-forgery before redeeming the code and binds a new confirmation grant to `HttpContext.Session`. The operator then confirms the displayed account using the server's **Sign in with login code** button; POST `/login` validates anti-forgery and confirms the grant in that same session. The app must not auto-click this confirmation, inject a replacement form, or move the exchange to a separate HTTP cookie jar.

In 2.4.7, there is no GET `/login/code` exchange view. GET `/login` with `LoginCode` renders the older account-confirmation page. That distinction is encoded by the scanned payload format, not guessed from a failed response or a version request.

## Narrow client change

- Modern canonical `/login/code[?returnUrl=...]#loginCode=...` QR: rebuild as `/login/code?returnUrl=<locally derived display path>#loginCode=<encoded code>` and let the existing WebView execute the official server flow.
- Legacy query QR, `code;baseUrl[;email]`, or raw code with a trusted configured origin: retain the existing `/login?LoginCode=...&returnUrl=...` route for older servers. Legacy-format inputs are **not** automatically upgraded for a modern server. Rescan a fresh modern QR instead. Modern codes are never downgraded or replayed on error.
- Reject mixed query/fragment secrets, unknown/duplicate/empty fields, malformed encoding, controls, credentials, HTTP, foreign origins and nonstandard ports. Ignore the QR's return target and derive the display path from the configured or pending Store ID.
- Retain consume-once process-local handoffs, no-cache exchange, CookieManager session continuity, no WebView state serialization and successful-display history cleanup **before** scanner capability probing. No production Activity, permission policy, HTTP transport or authentication form is changed.
- The legacy server protocol still transports its login code in a GET query and may place it in server access logs or transient WebView history, exactly as before. This fix does not claim fragment-level confidentiality for legacy inputs. The app does not persist either kind of login code in preferences, Intents, saved-instance state or explicit history storage; the current activity's history is scrubbed at exact display success. Process interruption cannot restore/retry a consumed code and requires a fresh scan.
- Account confirmation is a WebView button, **not** a second QR scan. Settings' native setup scanner remains available independently of optional built-in customer-camera scanning. Do not enable embedded camera permissions to work around login.

## Release delta classification

Base `3264ce839704b03580a1a95cbb5f12b9315c0772` differs from `v2.22.0` only in `docs/HID-FRAMING.md`, `docs/MERCHANT-COLLECTION-ACCEPTANCE.md` and `docs/ROADMAP.md`: pre-existing documentation/roadmap housekeeping, no production or build delta. This patch changes the login parser, Settings guidance, focused regression tests, version 2.22.1 / code 56, release notes and the stable GitHub APK metadata. Signing, remote CI, independent review and publication remain separate owner gates.

## Acceptance boundaries

Focused JVM tests cover modern parsing/round trips/secret-free GET query, legacy compatibility, hostile fields/origins/returns, canonical handoff validation, consume-once/pending Store configuration and non-replay recovery; existing source-wiring tests retain cache/history/cookie and scanner separation guards. Implementation verification also ran the full debug and release unit-test tasks with JDK 17.0.16+8, Android SDK 34 and the verified pinned Gradle 8.4 wrapper, strict dependency verification, rerun tasks and no build cache: **247 tests in each variant, zero failures/errors/skips**. Wrapper/dependency-integrity fixtures passed (including tampered-JAR rejection), and `git diff --check` passed. These tests do not execute Android WebView, Razor rendering, real server login or physical camera/NFC. Full clean lint/build, independent review and remote CI remain the release owner's gates.

Device acceptance still required: with optional customer camera **off**, use Settings' native scanner to scan a fresh 2.5.1 QR; verify the expected account, tap **Sign in with login code**, and verify the exact Store display. Check invalid/expired/reused QR behavior and interrupted/recreated login requiring a fresh scan. Repeat legacy-server confirmation separately if deploying on 2.4.7. No real merchant authentication, production check-in, payment, server changes or device installation is part of implementation verification.
