package com.southpawn.bari360.config;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** The production settings that must exist, and what is wrong with the ones that do not. Pure logic, easy to test. */
public final class RequiredSettings {

    static final List<String> NAMES = List.of("APPLINK_APP_ID", "APPLINK_PASSWORD", "APPLINK_BASE_URL",
            "DB_URL", "DB_USER", "DB_PASSWORD", "APP_BASE_URL");

    private RequiredSettings() {}

    /** One human-readable problem per bad setting; empty when everything is fine. Never includes a value. */
    public static List<String> problems(Function<String, String> lookup) {
        var problems = new ArrayList<String>();
        for (String name : NAMES) {
            String v = lookup.apply(name);
            if (v == null || v.isBlank()) problems.add(name + " is missing");
        }
        String base = lookup.apply("APP_BASE_URL");
        if (base != null && !base.isBlank() && !base.startsWith("https://")) {
            problems.add("APP_BASE_URL must be the public https:// address, e.g. https://bari360.example");
        }
        if (base != null && base.endsWith("/")) problems.add("APP_BASE_URL must not end with /");
        return problems;
    }
}
