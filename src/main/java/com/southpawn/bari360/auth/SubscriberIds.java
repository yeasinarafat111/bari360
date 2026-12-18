package com.southpawn.bari360.auth;

import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Applink subscriber ids are opaque: with number masking on they look like "tel:&lt;base64&gt;:banglalink". They are
 * stored exactly as given and matched as given. The only tolerance is the leading "tel:", which some callbacks add
 * or drop. Never log one unmasked: use {@link #mask}.
 */
public final class SubscriberIds {
    private static final Pattern SHAPE = Pattern.compile("(tel:)?[A-Za-z0-9+/=_.:-]{4,200}");

    private SubscriberIds() {}

    /** True for a plain-looking, bounded id (masked or an 8801 number). */
    public static boolean valid(String id) {
        return id != null && SHAPE.matcher(id.trim()).matches();
    }

    /** The values to try when looking an id up: as given, without "tel:", and with it. */
    public static List<String> candidates(String id) {
        if (id == null) return List.of();
        String t = id.trim();
        String bare = t.startsWith("tel:") ? t.substring(4) : t;
        return List.of(t, bare, "tel:" + bare).stream().distinct().toList();
    }

    /** A log-safe label: "***678" for a phone, "sub#a1b2c3" (a hash prefix) for anything else. */
    public static String mask(String id) {
        if (id == null || id.isBlank()) return "unknown";
        String bare = id.trim().replaceFirst("^tel:", "");
        if (bare.matches("\\d{10,15}")) return "***" + bare.substring(bare.length() - 3);
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(bare.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return "sub#" + HexFormat.of().formatHex(h, 0, 3);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
