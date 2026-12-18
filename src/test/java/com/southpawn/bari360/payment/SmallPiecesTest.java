package com.southpawn.bari360.payment;

import static org.junit.jupiter.api.Assertions.*;

import com.southpawn.bari360.config.PaymentProperties;
import com.southpawn.bari360.config.StaffRoles;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.technician.PayoutMethod;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SmallPiecesTest {

    static PaymentProperties props(String bank, String bkash) {
        return new PaymentProperties("City Bank", "Bari360 Ltd", bank, "Mirpur", bkash, new BigDecimal("10"),
                Map.of("ac", new BigDecimal("10"), "plumber", new BigDecimal("5"), "solar", new BigDecimal("15")));
    }

    @Test
    void moneyFormatsAndParses() {
        assertEquals("BDT 1,500", Money.format(new BigDecimal("1500.00")));
        assertEquals("BDT 1,500.50", Money.format(new BigDecimal("1500.5")));
        assertEquals(new BigDecimal("1500.00"), Money.parse("1,500"));
        assertEquals(new BigDecimal("99.50"), Money.parse(" 99.5 "));
        for (String bad : new String[]{null, "", "0", "-5", "abc", "12.345", "99999999999"}) assertNull(Money.parse(bad), bad);
    }

    @Test
    void commissionIsPerTradeWithADefault() {
        var policy = new CommissionPolicy(props("123456", null));
        var ac = policy.split(new BigDecimal("2000.00"), "AC");
        assertEquals(new BigDecimal("200.00"), ac.commission());
        assertEquals(new BigDecimal("1800.00"), ac.net());
        assertEquals(new BigDecimal("50.00"), policy.split(new BigDecimal("1000.00"), "Plumber").commission());
        assertEquals(new BigDecimal("150.00"), policy.split(new BigDecimal("1000.00"), "Solar").commission());
        assertEquals(new BigDecimal("100.00"), policy.split(new BigDecimal("1000.00"), "Fridge").commission());
        assertEquals(new BigDecimal("0.17"), policy.split(new BigDecimal("3.33"), "Plumber").commission(), "rounds half up");
    }

    @Test
    void payoutNumbersAreMasked() {
        assertEquals("••••••7890", Masking.mask("1234567890"));
        assertEquals("•••••••5678", Masking.mask("01712345678"));
        assertEquals("••••", Masking.mask("123"));
        assertEquals("", Masking.mask(null));
    }

    @Test
    void manualGatewayShowsConfiguredAccountsAndOnlyAdminConfirms() {
        var gateway = new ManualPaymentGateway(props("1234567890", "01700000000"));
        Payment p = new Payment();
        p.setId(7L);
        var how = gateway.initiate(p);
        assertEquals("B360-00007", how.paymentCode());
        assertEquals(2, how.channels().size());
        assertEquals(PayoutMethod.BANK, how.channels().get(0).method());
        assertEquals("01700000000", how.channels().get(1).lines().get(0).value());

        assertTrue(new ManualPaymentGateway(props(null, null)).initiate(p).channels().isEmpty());

        assertFalse(gateway.verify(p, new Actor(1L, "ADMIN")).confirmed(), "no reference yet");
        p.setCustomerReference("TX123456");
        assertTrue(gateway.verify(p, new Actor(1L, "ADMIN")).confirmed());
        assertFalse(gateway.verify(p, new Actor(2L, "TENANT")).confirmed());
        assertFalse(gateway.verify(p, Actor.system()).confirmed());
    }

    @Test
    void staffRolesComeOnlyFromConfiguration() {
        var staff = new StaffRoles("01711111111, 8801722222222", "+8801733333333");
        assertEquals(Role.ADMIN, staff.roleFor("8801711111111").orElseThrow());
        assertEquals(Role.ADMIN, staff.roleFor("8801722222222").orElseThrow());
        assertEquals(Role.INSPECTOR, staff.roleFor("8801733333333").orElseThrow());
        assertTrue(staff.roleFor("8801744444444").isEmpty());
        assertTrue(StaffRoles.none().roleFor("8801711111111").isEmpty());
    }

    @Test
    void checklistsAskForAGaugeReadingOnAppliances() {
        for (String trade : new String[]{"AC", "TV", "Fridge"}) {
            var items = ChecklistCatalog.forTrade(trade);
            assertEquals(java.util.List.of("guideline", "gauge", "leak", "electrical"), items.stream().map(ChecklistCatalog.Item::key).toList());
            assertTrue(items.get(1).readingRequired());
        }
        assertNotEquals(ChecklistCatalog.forTrade("AC"), ChecklistCatalog.forTrade("Plumber"));
    }
}
