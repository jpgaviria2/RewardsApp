package com.bitcoinrewards.nfcdisplay;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Parses login-code QR data without trusting QR-provided navigation targets. */
final class LoginCodePayloadParser {
    private static final int MAX_PAYLOAD = 8192;
    private static final int MAX_CODE = 4096;

    static final class ParsedPayload {
        final String origin;
        final String loginCode;
        final boolean legacy;
        ParsedPayload(String origin, String loginCode) {
            this(origin, loginCode, false);
        }
        ParsedPayload(String origin, String loginCode, boolean legacy) {
            this.origin = origin;
            this.loginCode = loginCode;
            this.legacy = legacy;
        }
    }

    static ParsedPayload parse(String payload, String configuredOrigin) {
        if (payload == null) throw invalid();
        String value = payload.trim();
        if (value.isEmpty() || value.length() > MAX_PAYLOAD) throw invalid();

        String configured = cleanConfiguredOrigin(configuredOrigin);
        String origin;
        String code;
        boolean legacy = true;

        if (looksLikeUrl(value)) {
            URI uri = parseHttpsUri(value);
            String path = uri.getRawPath() == null ? "" : uri.getRawPath();
            if (!("/login".equalsIgnoreCase(path) || "/login/code".equalsIgnoreCase(path))) throw invalid();
            origin = origin(uri);
            if (uri.getRawFragment() != null) {
                // BTCPay 2.5.1: the secret is a fragment, never part of the HTTP GET.
                if (!"/login/code".equals(path)) throw invalid();
                validateReturnQuery(uri.getRawQuery());
                code = exactField(uri.getRawFragment(), "loginCode");
                legacy = false;
            } else {
                code = legacyQueryCode(uri.getRawQuery());
            }
        } else if (value.indexOf(';') >= 0) {
            String[] parts = value.split(";", 3);
            if (parts.length < 2) throw invalid();
            code = parts[0].trim();
            URI base = parseHttpsUri(parts[1].trim());
            if (!isOriginOnly(base)) throw invalid();
            origin = origin(base);
        } else {
            if (configured.isEmpty()) throw invalid();
            origin = configured;
            code = value;
        }

        validateCode(code);
        if (!configured.isEmpty() && !ApiOrigin.sameOrigin(configured, origin)) throw invalid();
        return new ParsedPayload(origin, code, legacy);
    }

    static String buildTrustedLoginUrl(ParsedPayload payload, String displayUrl) {
        if (payload == null || displayUrl == null || !ApiOrigin.sameOrigin(payload.origin, displayUrl)) throw invalid();
        URI display = parseHttpsUri(displayUrl);
        String returnPath = display.getRawPath();
        if (returnPath == null || returnPath.isEmpty() || display.getRawQuery() != null || display.getRawFragment() != null) throw invalid();
        validateCode(payload.loginCode);
        // Legacy QR/raw inputs retain the pre-2.5 server confirmation route. Never auto-fallback or replay.
        if (payload.legacy) return payload.origin + "/login?LoginCode=" + encode(payload.loginCode) + "&returnUrl=" + encode(returnPath);
        return payload.origin + "/login/code?returnUrl=" + encode(returnPath) + "#loginCode=" + encode(payload.loginCode);
    }

    static boolean isTrustedLoginUrl(String loginUrl, String configuredOrigin, String displayUrl) {
        try {
            if (loginUrl == null || loginUrl.length() > MAX_PAYLOAD || !ApiOrigin.sameOrigin(configuredOrigin, loginUrl)) return false;
            URI uri = parseHttpsUri(loginUrl);
            if ("/login".equals(uri.getRawPath()) && uri.getRawFragment() == null) {
                String[] fields = uri.getRawQuery() == null ? new String[0] : uri.getRawQuery().split("&", -1);
                if (fields.length != 2) return false;
                String legacyCode = exactField(fields[0], "LoginCode");
                exactField(fields[1], "returnUrl");
                return buildTrustedLoginUrl(new ParsedPayload(origin(uri), legacyCode, true), displayUrl).equals(loginUrl);
            }
            if (!"/login/code".equals(uri.getRawPath())) return false;
            String code = exactField(uri.getRawFragment(), "loginCode");
            validateCode(code);
            String returnUrl = exactField(uri.getRawQuery(), "returnUrl");
            URI display = parseHttpsUri(displayUrl);
            return ApiOrigin.sameOrigin(configuredOrigin, displayUrl) && display.getRawQuery() == null && display.getRawFragment() == null
                && display.getRawPath().equals(returnUrl)
                && buildTrustedLoginUrl(new ParsedPayload(origin(uri), code), displayUrl).equals(loginUrl);
        } catch (Exception e) {
            return false;
        }
    }

    private static String exactField(String raw, String expectedKey) {
        if (raw == null || raw.indexOf('&') >= 0) throw invalid();
        int at = raw.indexOf('=');
        if (at <= 0 || !expectedKey.equals(raw.substring(0, at))) throw invalid();
        String value = decode(raw.substring(at + 1));
        if (value.isEmpty()) throw invalid();
        return value;
    }

    private static void validateReturnQuery(String rawQuery) {
        if (rawQuery != null) exactField(rawQuery, "returnUrl");
    }

    private static String cleanConfiguredOrigin(String configuredOrigin) {
        if (configuredOrigin == null || configuredOrigin.trim().isEmpty()) return "";
        return ApiOrigin.requireConfigured(configuredOrigin.trim()).toString();
    }

    private static URI parseHttpsUri(String value) {
        try {
            URI uri = new URI(value);
            int port = uri.getPort() == -1 ? 443 : uri.getPort();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null || port != 443) throw invalid();
            return uri;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw invalid();
        }
    }

    private static boolean isOriginOnly(URI uri) {
        String path = uri.getPath();
        return (path == null || path.isEmpty() || "/".equals(path)) && uri.getRawQuery() == null && uri.getRawFragment() == null;
    }

    private static String origin(URI uri) {
        return ApiOrigin.requireConfigured("https://" + uri.getHost()).toString();
    }

    private static String legacyQueryCode(String rawQuery) {
        if (rawQuery == null) throw invalid();
        String code = null;
        boolean hasReturn = false;
        for (String item : rawQuery.split("&", -1)) {
            int at = item.indexOf('=');
            if (at <= 0 || at == item.length() - 1) throw invalid();
            String key = decode(item.substring(0, at));
            String value = decode(item.substring(at + 1));
            if ("loginCode".equalsIgnoreCase(key) && code == null) code = value;
            else if ("returnUrl".equalsIgnoreCase(key) && !hasReturn) hasReturn = true;
            else throw invalid();
        }
        if (code == null) throw invalid();
        return code;
    }

    private static void validateCode(String code) {
        if (code == null || code.isEmpty() || code.length() > MAX_CODE) throw invalid();
        for (int i = 0; i < code.length(); i++) {
            if (Character.isISOControl(code.charAt(i))) throw invalid();
        }
    }

    private static boolean looksLikeUrl(String value) {
        return value.regionMatches(true, 0, "https://", 0, 8) || value.regionMatches(true, 0, "http://", 0, 7);
    }

    private static String decode(String value) {
        try {
            for (int i = 0; i < value.length(); i++) {
                if (value.charAt(i) == '%' && (i + 2 >= value.length() || !isHex(value.charAt(i + 1)) || !isHex(value.charAt(i + 2)))) throw invalid();
            }
            String decoded = URLDecoder.decode(value, StandardCharsets.UTF_8.name());
            if (decoded.indexOf('\uFFFD') >= 0) throw invalid();
            return decoded;
        }
        catch (Exception e) { throw invalid(); }
    }

    private static boolean isHex(char value) {
        return (value >= '0' && value <= '9') || (value >= 'a' && value <= 'f') || (value >= 'A' && value <= 'F');
    }

    private static String encode(String value) {
        try { return URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20"); }
        catch (Exception e) { throw invalid(); }
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Invalid BTCPay login code payload");
    }

    private LoginCodePayloadParser() { }
}
