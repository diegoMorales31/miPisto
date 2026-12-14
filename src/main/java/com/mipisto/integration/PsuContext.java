package com.mipisto.integration;

import jakarta.servlet.http.HttpServletRequest;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The browser of the user who started a sync, for the PSU headers of Enable Banking. With them a bank read
 * counts as "user present" and is not limited to the few background reads per day banks allow under PSD2.
 * {@code null} wherever a PsuContext is expected means a background read (e.g. the daily schedule), which
 * per Enable Banking's docs must send no PSU headers at all.
 */
public record PsuContext(String ipAddress, String userAgent, String referer, String accept,
                         String acceptCharset, String acceptEncoding, String acceptLanguage) {

    public static PsuContext from(HttpServletRequest request) {
        return new PsuContext(request.getRemoteAddr(), request.getHeader("User-Agent"),
                request.getHeader("Referer"), request.getHeader("Accept"), request.getHeader("Accept-Charset"),
                request.getHeader("Accept-Encoding"), request.getHeader("Accept-Language"));
    }

    /** Enable Banking header name → value, only for the values we have. */
    public Map<String, String> availableHeaders() {
        Map<String, String> headers = new LinkedHashMap<>();
        put(headers, "Psu-Ip-Address", ipAddress);
        put(headers, "Psu-User-Agent", userAgent);
        put(headers, "Psu-Referer", referer);
        put(headers, "Psu-Accept", accept);
        put(headers, "Psu-Accept-Charset", acceptCharset);
        put(headers, "Psu-Accept-Encoding", acceptEncoding);
        put(headers, "Psu-Accept-Language", acceptLanguage);
        return headers;
    }

    private static void put(Map<String, String> headers, String name, String value) {
        if (value != null && !value.isBlank()) {
            headers.put(name, value);
        }
    }
}
