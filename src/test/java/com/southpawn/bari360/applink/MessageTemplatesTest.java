package com.southpawn.bari360.applink;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MessageTemplatesTest {
    @Test
    void texts() {
        assertEquals("Bari360 sign-in code: 123456. Valid for 5 minutes.", MessageTemplates.signInCode("123456"));
        assertEquals("Your Bari360 landlord plan is active.", MessageTemplates.planActive());
    }

    @Test
    void rentTextsShowWholeTakaWithThousandsSeparators() {
        var rent = new java.math.BigDecimal("12000.00");
        assertEquals("Rent reminder: BDT 12,000 for 2026-12 is due. - Bari360", MessageTemplates.rentReminder(rent, "2026-12"));
        assertEquals("Rent received: BDT 12,000 for 2026-12. Thank you. - Bari360", MessageTemplates.rentReceipt(rent, "2026-12"));
    }
}
