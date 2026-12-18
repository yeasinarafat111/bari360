package com.southpawn.bari360.applink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Applink may append an ad to each SMS, so every template must stay plain ASCII and at most 100 characters. */
class MessageTemplatesTest {
    private static final String LONG = "A".repeat(60);
    private static final String BANGLA = "\u09B0\u09B9\u09BF\u09AE";

    @Test
    void texts() {
        assertEquals("Your Bari360 landlord plan is active.", MessageTemplates.planActive());
    }

    @Test
    void rentTextsShowWholeTakaWithThousandsSeparators() {
        var rent = new BigDecimal("12000.00");
        assertEquals("Rent reminder: BDT 12,000 for 2026-12 is due. - Bari360", MessageTemplates.rentReminder(rent, "2026-12"));
        assertEquals("Rent received: BDT 12,000 for 2026-12. Thank you. - Bari360", MessageTemplates.rentReceipt(rent, "2026-12"));
    }

    @Test
    void everyTemplateIsAsciiAndAtMost100CharactersEvenWithLongInput() throws Exception {
        int checked = 0;
        for (Method m : MessageTemplates.class.getDeclaredMethods()) {
            if (!Modifier.isPublic(m.getModifiers()) || !Modifier.isStatic(m.getModifiers())
                    || m.getReturnType() != String.class) continue;
            for (String filler : List.of(LONG, BANGLA)) {
                Object[] args = new Object[m.getParameterCount()];
                Class<?>[] types = m.getParameterTypes();
                for (int i = 0; i < args.length; i++) args[i] = sample(types[i], filler);
                String text = (String) m.invoke(null, args);
                assertTrue(text.length() <= MessageTemplates.MAX_LENGTH,
                        m.getName() + " is " + text.length() + " characters: " + text);
                assertTrue(text.chars().allMatch(c -> c >= 0x20 && c <= 0x7E), m.getName() + " has non-ASCII text: " + text);
            }
            checked++;
        }
        assertTrue(checked > 40, "expected to check every template, checked " + checked);
    }

    @Test
    void banglaNamesAreDroppedNotSentAsQuestionMarks() {
        assertEquals("-", MessageTemplates.t(BANGLA, 10));
        assertEquals("Rahim", MessageTemplates.t("Rahim " + BANGLA, 10));
        assertFalse(MessageTemplates.tenancyRejected(BANGLA).contains("?"));
    }

    private static Object sample(Class<?> type, String filler) {
        if (type == String.class) return filler.equals(LONG) ? LONG : filler;
        if (type == Long.class) return 99_999_999L;
        if (type == int.class) return 5;
        if (type == boolean.class) return true;
        if (type == BigDecimal.class) return new BigDecimal("12345678.00");
        if (type == Map.class) {
            Map<String, String> m = new LinkedHashMap<>();
            for (int i = 0; i < 6; i++) m.put(filler + i, "12345678");
            return m;
        }
        throw new IllegalArgumentException("add a sample for " + type);
    }
}
