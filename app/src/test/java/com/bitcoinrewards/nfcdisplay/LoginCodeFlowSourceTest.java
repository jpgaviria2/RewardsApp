package com.bitcoinrewards.nfcdisplay;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import static org.junit.Assert.*;

public class LoginCodeFlowSourceTest {
    @Test public void settingsExposesNativeLoginScannerAndKeepsScannerProvisioningSeparate() throws Exception {
        String settings = source("src/main/java/com/bitcoinrewards/nfcdisplay/SettingsActivity.java");
        String layout = source("src/main/res/layout/activity_settings.xml");
        assertTrue(layout.contains("@+id/btn_scan_store_qr"));
        assertTrue(layout.contains("Scan Store QR, then login QR"));
        assertTrue(layout.contains("@+id/btn_scan_login_code"));
        assertTrue(layout.contains("Scan BTCPay login QR"));
        assertTrue(layout.contains("@+id/btn_save_scanner"));
        assertTrue(layout.contains("confirm the displayed account and tap Sign in with login code"));
        assertTrue(layout.contains("This is a button, not another scan"));
        assertTrue(layout.contains("optional built-in customer camera scanning can stay off"));
        assertTrue(settings.contains("new Intent(this, LoginCodeScanActivity.class)"));
        assertTrue(settings.contains("scan.putExtra(LoginCodeScanActivity.EXTRA_STORE_QR_MODE, true)"));
        assertTrue(settings.contains("StoreQrPayloadParser.parse(rawStore)"));
        assertTrue(settings.contains(".setTitle(\"Confirm Store QR\")"));
        assertTrue(settings.contains(".setPositiveButton(\"Scan login QR\""));
        assertTrue(settings.contains("The BTCPay server will be read from the login QR."));
        assertTrue(settings.contains("url.setText(hasOrigin ? parsed.origin : \"\")"));
        assertTrue(settings.contains("startLoginScan(true)"));
        assertTrue(settings.contains("displayConfigurationUsable"));
        assertTrue(settings.contains("scannerConfigurationUsable"));
    }

    @Test public void storeQrIsNotPersistedAndScannerDoesNotOpenUntilCheckInAccessIsVerified() throws Exception {
        String settings = source("src/main/java/com/bitcoinrewards/nfcdisplay/SettingsActivity.java");
        String main = source("src/main/java/com/bitcoinrewards/nfcdisplay/MainActivity.java");
        String scanner = source("src/main/java/com/bitcoinrewards/nfcdisplay/LoginCodeScanActivity.java");
        assertTrue(settings.contains("OneTimeDisplayLoginHandoff.publishWithPendingConfiguration"));
        assertTrue(main.contains("OneTimeDisplayLoginHandoff.consume()"));
        int pageFinished = main.indexOf("public void onPageFinished");
        int successfulDisplay = main.indexOf("successfulMainFrame && trustedDisplayUrl.equals(url)", pageFinished);
        int scrubbed = main.indexOf("scrubCompletedLoginExchange(view)", successfulDisplay);
        int probe = main.indexOf("beginCheckInCapabilityProbe(view, url)", successfulDisplay);
        int authorizedCallback = main.indexOf("if (authorized) finishAuthorizedDisplay", probe);
        int authorizedMethod = main.indexOf("private void finishAuthorizedDisplay");
        int committed = main.indexOf("SettingsActivity.commitDisplayConfiguration", authorizedMethod);
        assertTrue(pageFinished >= 0 && successfulDisplay > pageFinished);
        assertTrue(scrubbed > successfulDisplay && probe > scrubbed);
        assertTrue(authorizedCallback > probe && authorizedMethod > pageFinished && committed > authorizedMethod);
        assertTrue(main.contains("scannerPageEligible = false;\n                    updateInlineScannerState();\n                    beginCheckInCapabilityProbe"));
        assertTrue(main.contains("scannerPageEligible = checkInCapabilityVerified && successfulMainFrame"));
        assertTrue(main.contains("checkInCapabilityVerified = true;\n        scannerPageEligible = checkInCapabilityVerified"));
        assertFalse(settings.contains("if (fromStoreQr) persistDisplayConfiguration"));
        assertTrue(settings.contains("The scanned Store QR was not saved"));
        assertTrue(settings.contains("STATE_STORE_QR_SETUP_PENDING"));
        assertTrue(settings.contains("state.putBoolean(STATE_STORE_QR_SETUP_PENDING"));
        assertTrue(settings.contains("STATE_CONFIRMING_STORE_QR"));
        assertTrue(settings.contains("restorePreStoreQrFields()"));
        assertTrue(settings.contains("if (storeQrSetupPending && pendingStoreOrigin != null && pendingStoreId != null)"));
        assertTrue(settings.contains("String configured = fromStoreQr && pendingStoreOrigin != null"));
        assertTrue(settings.contains("String storeId = fromStoreQr && pendingStoreId != null"));
        assertTrue(settings.contains(".setPositiveButton(\"Scan login QR\", (dialog, which) -> {\n                confirmingStoreQr = false;"));
        assertTrue(main.contains("STATE_PENDING_DISPLAY_COMMIT"));
        assertTrue(main.contains("state.putBoolean(STATE_PENDING_DISPLAY_COMMIT"));
        assertTrue(scanner.contains("StoreQrPayloadParser.parse(payload)"));
        assertTrue(scanner.contains("Not a valid Store QR"));
    }

    @Test public void secretLoginUrlUsesOnlyConsumeOnceProcessMemory() throws Exception {
        String main = source("src/main/java/com/bitcoinrewards/nfcdisplay/MainActivity.java");
        String settings = source("src/main/java/com/bitcoinrewards/nfcdisplay/SettingsActivity.java");
        String scanner = source("src/main/java/com/bitcoinrewards/nfcdisplay/LoginCodeScanActivity.java");
        assertTrue(settings.contains("OneTimeDisplayLoginHandoff.publish(loginUrl)"));
        assertTrue(settings.contains("OneTimeDisplayLoginHandoff.publishWithPendingConfiguration"));
        assertTrue(main.contains("OneTimeDisplayLoginHandoff.consume()"));
        assertTrue(scanner.contains("OneTimeLoginHandoff.publish(payload)"));
        assertTrue(settings.contains("String raw = OneTimeLoginHandoff.consume()"));
        assertFalse(main.contains("getStringExtra"));
        assertFalse(settings.contains("putExtra(MainActivity"));
        assertFalse(scanner.contains("putExtra"));
        assertFalse(main.contains("EXTRA_LOGIN_URL"));
        assertFalse(settings.contains("putString(loginUrl"));
        assertTrue(main.contains("new TrustedDisplayRecovery(\n            trustedDisplayUrl"));
        assertTrue(main.contains("webView.loadUrl(trustedDisplayUrl)"));
        assertFalse(main.contains("webView.loadUrl(requestedLogin)"));
    }

    @Test public void loginExchangeAvoidsCacheThenClearsHistoryAtExactDisplayUrl() throws Exception {
        String main = source("src/main/java/com/bitcoinrewards/nfcdisplay/MainActivity.java");
        assertTrue(main.contains("WebSettings.LOAD_NO_CACHE"));
        assertTrue(main.contains("trustedDisplayUrl.equals(url)"));
        assertTrue(main.contains("view.clearHistory()"));
        assertTrue(main.contains("setCacheMode(WebSettings.LOAD_DEFAULT)"));
        assertTrue(main.contains("private void scrubCompletedLoginExchange(WebView view)"));
        assertTrue(main.contains("scrubCompletedLoginExchange(view);\n                    checkInCapabilityVerified = false;"));
        assertTrue(main.indexOf("view.clearHistory()") < main.lastIndexOf("setCacheMode(WebSettings.LOAD_DEFAULT)"));
        assertTrue(main.contains("CookieManager.getInstance().setAcceptCookie(true)"));
        assertFalse(main.contains("session_cookies"));
    }

    @Test public void successfulLoginScanReplacesStaleMainActivity() throws Exception {
        String settings = source("src/main/java/com/bitcoinrewards/nfcdisplay/SettingsActivity.java");
        String manifest = source("src/main/AndroidManifest.xml");
        assertTrue(settings.contains("main.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)"));
        assertTrue(settings.indexOf("OneTimeDisplayLoginHandoff.publish(loginUrl)")
            < settings.indexOf("main.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)"));
        assertFalse(settings.contains("Intent.FLAG_ACTIVITY_SINGLE_TOP"));
        assertFalse(manifest.contains("android:launchMode=\"singleTop\""));
    }

    @Test public void exportedMainActivityNeverAcceptsExternalSecretUrls() throws Exception {
        String manifest = source("src/main/AndroidManifest.xml");
        String main = source("src/main/java/com/bitcoinrewards/nfcdisplay/MainActivity.java");
        assertTrue(manifest.contains("android:name=\".MainActivity\""));
        assertTrue(manifest.contains("android:exported=\"true\""));
        assertFalse(main.contains("getIntent().getData"));
        assertFalse(main.contains("getIntent().getStringExtra"));
        assertFalse(main.contains("loadUrl(getIntent"));
    }

    private static String source(String path) throws Exception {
        return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    }
}
