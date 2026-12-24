package com.bitcoinrewards.nfcdisplay;

import org.junit.Test;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

public class LoginCodeFragmentExchangeTest {
    private static final String ORIGIN = "https://btcpay.example";
    private static final String DISPLAY = ORIGIN + "/plugins/bitcoin-rewards/store%20id/display";
    private static final String RETURN = "%2Fplugins%2Fbitcoin-rewards%2Fstore%2520id%2Fdisplay";
    private static final String LOGIN = ORIGIN + "/login/code?returnUrl=" + RETURN + "#loginCode=code";

    @Test public void canonicalFragmentQrUsesServerExchangeAndIgnoresForeignReturn() {
        LoginCodePayloadParser.ParsedPayload parsed = LoginCodePayloadParser.parse(
            ORIGIN + "/login/code?returnUrl=https%3A%2F%2Fevil.test%2Fadmin#loginCode=short%2Bcode", ORIGIN);
        assertEquals(ORIGIN, parsed.origin);
        assertEquals("short+code", parsed.loginCode);
        assertFalse(parsed.legacy);
        String login = LoginCodePayloadParser.buildTrustedLoginUrl(parsed, DISPLAY);
        assertEquals(ORIGIN + "/login/code?returnUrl=" + RETURN + "#loginCode=short%2Bcode", login);
        assertFalse(login.contains("evil.test"));
        assertTrue(LoginCodePayloadParser.isTrustedLoginUrl(login, ORIGIN, DISPLAY));
    }

    @Test public void legacyInputsRetainOlderServerConfirmationWithoutAutomaticFallback() {
        for (String payload : new String[] {ORIGIN + "/login?returnUrl=%2Fadmin&LoginCode=code",
            ORIGIN + "/login/code?loginCode=code", "code;" + ORIGIN + ";operator@example.test", "code"}) {
            LoginCodePayloadParser.ParsedPayload parsed = LoginCodePayloadParser.parse(payload, ORIGIN);
            assertTrue(parsed.legacy);
            String login = LoginCodePayloadParser.buildTrustedLoginUrl(parsed, DISPLAY);
            assertEquals(ORIGIN + "/login?LoginCode=code&returnUrl=" + RETURN, login);
            assertTrue(LoginCodePayloadParser.isTrustedLoginUrl(login, ORIGIN, DISPLAY));
        }
    }

    @Test public void fragmentMaySupplyOriginForStoreQrOnboarding() {
        assertEquals(ORIGIN, LoginCodePayloadParser.parse(ORIGIN + "/login/code#loginCode=code", "").origin);
        assertEquals(ORIGIN, LoginCodePayloadParser.parse("code;" + ORIGIN, "").origin);
        assertRejected("code", "");
    }

    @Test public void secretRoundTripsWithoutEnteringModernGetPathOrQuery() throws Exception {
        for (String code : new String[] {"short+code", "a/b=c==", "a&returnUrl=https://evil.test", "percent%23hash#", "space code", "caf\u00e9"}) {
            String login = LoginCodePayloadParser.buildTrustedLoginUrl(new LoginCodePayloadParser.ParsedPayload(ORIGIN, code), DISPLAY);
            URI uri = new URI(login);
            assertEquals("/login/code", uri.getRawPath());
            assertEquals("returnUrl=" + RETURN, uri.getRawQuery());
            // BTCPay reads URLSearchParams(location.hash.slice(1)).get('loginCode').
            assertEquals(code, URLDecoder.decode(uri.getRawFragment().substring("loginCode=".length()), StandardCharsets.UTF_8.name()));
            assertTrue(LoginCodePayloadParser.isTrustedLoginUrl(login, ORIGIN, DISPLAY));
            assertEquals(code, LoginCodePayloadParser.parse(login, ORIGIN).loginCode);
        }
    }

    @Test public void rejectsHttpForeignOriginsCredentialsPortsAndEncodedRoutes() {
        for (String prefix : new String[] {"http://btcpay.example", "https://evil.test", "https://btcpay.example.evil.test", "https://user@btcpay.example", "https://btcpay.example:444"}) {
            assertRejected(prefix + "/login/code#loginCode=code", ORIGIN);
        }
        assertRejected(ORIGIN + "/stores#loginCode=code", ORIGIN);
        assertRejected(ORIGIN + "/login#loginCode=code", ORIGIN);
        assertRejected(ORIGIN + "/login/%63ode#loginCode=code", ORIGIN);
        assertRejected("code;https://evil.test", ORIGIN);
    }

    @Test public void rejectsAmbiguousUnknownEmptyAndMalformedQrFields() {
        for (String suffix : new String[] {
            "#loginCode=", "#loginCode", "#LoginCode=code", "#loginCode=one&loginCode=two",
            "#loginCode=code&unknown=value", "#unknown=code", "#loginCode=bad%2", "#loginCode=%FF",
            "#loginCode=bad%00code", "#loginCode=bad%0Acode", "#loginCode=bad%09code",
            "?loginCode=query#loginCode=fragment", "?returnUrl=%2Fa&returnUrl=%2Fb#loginCode=code",
            "?returnUrl=#loginCode=code", "?returnUrl=%GG#loginCode=code", "?other=value#loginCode=code",
            "?LoginCode=one&logincode=two", "?LoginCode=code&unknown=value",
            "?LoginCode=code&returnUrl=%2Fa&returnUrl=%2Fb", "?LoginCode=", "?LoginCode",
            "?LoginCode=code&", "?LoginCode=code&returnUrl=", "?LoginCode=code#other=value"
        }) assertRejected(ORIGIN + "/login/code" + suffix, ORIGIN);
    }

    @Test public void modernHandoffRequiresExactlyLocallyConstructedCanonicalUrl() {
        assertTrue(LoginCodePayloadParser.isTrustedLoginUrl(LOGIN, ORIGIN, DISPLAY));
        for (String url : new String[] {
            LOGIN.replace("/login/code", "/LOGIN/CODE"),
            LOGIN.replace("returnUrl=", "ReturnUrl="), LOGIN.replace("#loginCode=", "#LoginCode="),
            LOGIN + "&extra=value", LOGIN + "&loginCode=two",
            LOGIN.replace("#loginCode=code", "&loginCode=code"),
            LOGIN.replace(RETURN, "%2Fstores"), LOGIN.replace(ORIGIN, "https://evil.test"),
            LOGIN.replace("#loginCode=code", "#loginCode="),
            LOGIN.replace("#loginCode=code", "#loginCode=bad%2"),
            LOGIN.replace("#loginCode=code", "#loginCode=bad%00code"),
            LOGIN.replace("#loginCode=code", "&returnUrl=" + RETURN + "#loginCode=code"),
            LOGIN.replace("#loginCode=code", "&extra=value#loginCode=code")
        }) assertFalse("Must reject noncanonical handoff", LoginCodePayloadParser.isTrustedLoginUrl(url, ORIGIN, DISPLAY));
        assertFalse(LoginCodePayloadParser.isTrustedLoginUrl(LOGIN, ORIGIN, DISPLAY + "?query=1"));
        assertFalse(LoginCodePayloadParser.isTrustedLoginUrl(LOGIN, ORIGIN, DISPLAY + "#fragment"));
    }

    @Test public void modernLoginSurvivesOnlyConsumeOnceMemoryHandoffs() {
        OneTimeLoginHandoff.clear();
        OneTimeDisplayLoginHandoff.clear();
        try {
            OneTimeLoginHandoff.publish(ORIGIN + "/login/code#loginCode=code");
            LoginCodePayloadParser.ParsedPayload parsed = LoginCodePayloadParser.parse(OneTimeLoginHandoff.consume(), ORIGIN);
            assertNull(OneTimeLoginHandoff.consume());
            OneTimeDisplayLoginHandoff.publishWithPendingConfiguration(
                LoginCodePayloadParser.buildTrustedLoginUrl(parsed, DISPLAY), ORIGIN, "store id");
            OneTimeDisplayLoginHandoff.Request request = OneTimeDisplayLoginHandoff.consume();
            assertEquals(LOGIN, request.loginUrl);
            assertEquals("store id", request.pendingStoreId);
            assertTrue(request.hasPendingConfiguration());
            assertTrue(LoginCodePayloadParser.isTrustedLoginUrl(request.loginUrl, request.pendingOrigin, DISPLAY));
            // Recreation/process restart cannot recover or replay an already-consumed code.
            assertNull(OneTimeDisplayLoginHandoff.consume());
            assertFalse(LoginCodePayloadParser.isTrustedLoginUrl(null, ORIGIN, DISPLAY));
            OneTimeDisplayLoginHandoff.publish(LOGIN);
            OneTimeDisplayLoginHandoff.clear();
            assertNull(OneTimeDisplayLoginHandoff.consume());
        } finally {
            OneTimeLoginHandoff.clear();
            OneTimeDisplayLoginHandoff.clear();
        }
    }

    @Test public void rejectsMissingOversizedAndControlPayloads() {
        assertRejected(null, ORIGIN);
        assertRejected("", ORIGIN);
        assertRejected(new String(new char[8193]).replace('\0', 'x'), ORIGIN);
        assertRejected(new String(new char[4097]).replace('\0', 'x'), ORIGIN);
        assertRejected("code\u0000inside", ORIGIN);
        assertFalse(LoginCodePayloadParser.isTrustedLoginUrl(null, ORIGIN, DISPLAY));
    }

    @Test public void trustedReturnRequiresSameOriginDisplayWithoutQueryOrFragment() {
        for (String display : new String[] {"https://evil.test/display", DISPLAY + "?x=1", DISPLAY + "#x"}) {
            try {
                LoginCodePayloadParser.buildTrustedLoginUrl(new LoginCodePayloadParser.ParsedPayload(ORIGIN, "code"), display);
                fail("Expected rejection");
            } catch (IllegalArgumentException expected) { }
        }
    }

    private static void assertRejected(String payload, String configured) {
        try {
            LoginCodePayloadParser.parse(payload, configured);
            fail("Expected rejection");
        } catch (IllegalArgumentException expected) { }
    }
}
