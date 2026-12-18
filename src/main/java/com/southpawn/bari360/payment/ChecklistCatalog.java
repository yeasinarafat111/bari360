package com.southpawn.bari360.payment;

import java.util.List;
import java.util.Locale;

/** The inspector's checklist for each trade. Appliances (AC, TV, fridge) follow the manufacturer's guideline. */
public final class ChecklistCatalog {
    private ChecklistCatalog() {}

    public record Item(String key, String label, boolean readingRequired) {}

    private static final List<Item> APPLIANCE = List.of(
            new Item("guideline", "Manufacturer guideline followed", false),
            new Item("gauge", "Gauge / pressure reading with temperature", true),
            new Item("leak", "Leak test done", false),
            new Item("electrical", "Electrical safety check", false));

    private static final List<Item> PLUMBER = List.of(
            new Item("scope", "Work matches what was agreed", false),
            new Item("pressure", "Water pressure reading", true),
            new Item("leak", "Leak test done", false),
            new Item("finish", "Fittings secure and site left clean", false));

    private static final List<Item> ELECTRICIAN = List.of(
            new Item("scope", "Work matches what was agreed", false),
            new Item("earthing", "Earthing / insulation reading", true),
            new Item("electrical", "Electrical safety check", false),
            new Item("finish", "Wiring neat and covered", false));

    private static final List<Item> LIFT = List.of(
            new Item("guideline", "Manufacturer guideline followed", false),
            new Item("testrun", "Test run result (floors, noise, door timing)", true),
            new Item("safety", "Safety devices and emergency stop checked", false),
            new Item("electrical", "Electrical safety check", false));

    private static final List<Item> CCTV = List.of(
            new Item("scope", "Cameras installed as agreed", false),
            new Item("coverage", "Every camera records and shows a clear picture", false),
            new Item("cabling", "Cabling secure and weatherproof", false),
            new Item("electrical", "Electrical safety check", false));

    private static final List<Item> SOLAR = List.of(
            new Item("guideline", "Manufacturer guideline followed", false),
            new Item("output", "Output reading (voltage / current) at the panel", true),
            new Item("mounting", "Mounting secure and sealed", false),
            new Item("electrical", "Earthing and electrical safety check", false));

    public static List<Item> forTrade(String trade) {
        String t = trade == null ? "" : trade.trim().toLowerCase(Locale.ROOT);
        return switch (t) {
            case "plumber" -> PLUMBER;
            case "electrician" -> ELECTRICIAN;
            case "lift" -> LIFT;
            case "cctv" -> CCTV;
            case "solar" -> SOLAR;
            default -> APPLIANCE; // AC, TV, fridge and anything else with a manufacturer guideline
        };
    }
}
