package com.southpawn.bari360.auth;

/** A return URL (?next=) is followed only if it is a path on this site: starts with a single "/", no scheme, no host. */
public final class SafeRedirect {
    private SafeRedirect() {}

    /** The path if safe, otherwise null. */
    public static String path(String next) {
        if (next == null) return null;
        String n = next.trim();
        if (n.length() > 200 || !n.startsWith("/") || n.startsWith("//") || n.startsWith("/\\")) return null;
        for (char c : n.toCharArray()) {
            if (c < 0x20 || c == 0x7F || c == '\\') return null; // control characters and backslashes can hide a host
        }
        return n;
    }

    public static String pathOr(String next, String fallback) {
        String p = path(next);
        return p == null ? fallback : p;
    }
}
