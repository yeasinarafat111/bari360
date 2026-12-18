package com.southpawn.bari360.technician;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Standard Dhaka rate card per trade so technicians quote transparent prices. */
public final class RateCard {

    public record RateItem(String code, String label, BigDecimal standardPrice, BigDecimal minPrice,
                           BigDecimal maxPrice) {}

    private static final Map<String, List<RateItem>> BY_TRADE = Map.of(
            "AC", List.of(
                    new RateItem("AC_SERVICING", "Split AC basic servicing & wash", bd(800), bd(600), bd(1500)),
                    new RateItem("AC_MASTER_WASH", "AC master servicing (jet wash)", bd(1500), bd(1200), bd(2500)),
                    new RateItem("AC_GAS_REFILL", "AC gas refill (with gauge check)", bd(2500), bd(2000), bd(4500)),
                    new RateItem("AC_INSTALL", "AC installation / uninstallation", bd(2000), bd(1500), bd(3500))),
            "Plumber", List.of(
                    new RateItem("PLUMB_TAP", "Tap / faucet repair or replacement", bd(400), bd(300), bd(800)),
                    new RateItem("PLUMB_LEAK", "Pipe leak repair", bd(700), bd(500), bd(1500)),
                    new RateItem("PLUMB_BLOCK", "Sink / drain blockage clearing", bd(600), bd(400), bd(1200))),
            "Electrician", List.of(
                    new RateItem("ELEC_SWITCH", "Switchboard / socket repair", bd(400), bd(300), bd(900)),
                    new RateItem("ELEC_FAN", "Ceiling fan installation / repair", bd(500), bd(350), bd(1000)),
                    new RateItem("ELEC_BREAKER", "Circuit breaker / wiring fault", bd(900), bd(600), bd(2000))),
            "Lift", List.of(
                    new RateItem("LIFT_CHECK", "Lift monthly inspection & lubrication", bd(3000), bd(2500), bd(5000)),
                    new RateItem("LIFT_DOOR", "Lift door sensor / alignment repair", bd(2500), bd(1800), bd(5000))),
            "CCTV", List.of(
                    new RateItem("CCTV_CAM", "Single camera install / repair", bd(800), bd(500), bd(1500)),
                    new RateItem("CCTV_DVR", "DVR / NVR troubleshooting", bd(1200), bd(800), bd(2500))),
            "Solar", List.of(
                    new RateItem("SOLAR_CLEAN", "Panel cleaning & inverter check", bd(1500), bd(1000), bd(3000)),
                    new RateItem("SOLAR_BATTERY", "Solar battery / controller service", bd(2000), bd(1500), bd(4000))));

    private RateCard() {}

    public static List<RateItem> forTrade(String trade) {
        if (trade == null || trade.isBlank()) return List.of();
        for (var entry : BY_TRADE.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(trade.trim())) {
                return entry.getValue();
            }
        }
        return List.of(new RateItem("GENERAL", "Standard inspection & repair", bd(500), bd(300), bd(5000)));
    }

    public static RateItem find(String trade, String code) {
        if (code == null || code.isBlank()) return null;
        return forTrade(trade).stream()
                .filter(i -> i.code().equalsIgnoreCase(code.trim()))
                .findFirst()
                .orElse(null);
    }

    private static BigDecimal bd(int amount) {
        return BigDecimal.valueOf(amount);
    }
}
