package com.southpawn.bari360.rent;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.applink.SmsSender;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.building.Building;
import com.southpawn.bari360.building.BuildingRepository;
import com.southpawn.bari360.building.Flat;
import com.southpawn.bari360.building.FlatRepository;
import com.southpawn.bari360.rent.RentViews.*;
import com.southpawn.bari360.tenancy.Tenancy;
import com.southpawn.bari360.tenancy.TenancyRepository;
import com.southpawn.bari360.tenancy.TenancyStatus;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RentServiceTest {

    static final Long LANDLORD = 1L, OTHER = 99L, TENANT = 2L, TENANCY = 10L, FLAT = 20L, BUILDING = 30L;
    static final String TENANT_PHONE = "8801711111111";

    RentRecordRepository records = mock(RentRecordRepository.class);
    TenancyRepository tenancies = mock(TenancyRepository.class);
    FlatRepository flats = mock(FlatRepository.class);
    BuildingRepository buildings = mock(BuildingRepository.class);
    UserRepository users = mock(UserRepository.class);
    SmsSender sms = mock(SmsSender.class);
    Clock clock = Clock.fixed(Instant.parse("2026-12-15T10:00:00Z"), ZoneOffset.UTC);
    RentService service = new RentService(records, tenancies, flats, buildings, users, sms, clock);

    Tenancy tenancy = new Tenancy();
    RentRecord saved;

    @BeforeEach
    void world() {
        tenancy.setId(TENANCY);
        tenancy.setFlatId(FLAT);
        tenancy.setTenantId(TENANT);
        tenancy.setStatus(TenancyStatus.APPROVED);
        var flat = new Flat();
        flat.setId(FLAT);
        flat.setBuildingId(BUILDING);
        flat.setLabel("A1");
        flat.setMonthlyRent(new BigDecimal("12000"));
        var building = new Building();
        building.setId(BUILDING);
        building.setOwnerId(LANDLORD);
        building.setName("Rahman Villa");
        var tenant = new User();
        tenant.setId(TENANT);
        tenant.setPhone(TENANT_PHONE);
        tenant.setName("Nadia");
        when(tenancies.findById(TENANCY)).thenReturn(Optional.of(tenancy));
        when(tenancies.findByFlatId(FLAT)).thenReturn(List.of(tenancy));
        when(tenancies.findByTenantId(TENANT)).thenReturn(List.of(tenancy));
        when(flats.findById(FLAT)).thenReturn(Optional.of(flat));
        when(flats.findByBuildingId(BUILDING)).thenReturn(List.of(flat));
        when(buildings.findById(BUILDING)).thenReturn(Optional.of(building));
        when(buildings.findByOwnerId(LANDLORD)).thenReturn(List.of(building));
        when(users.findById(TENANT)).thenReturn(Optional.of(tenant));
        when(records.findByTenancyIdAndMonth(anyLong(), anyString())).thenAnswer(i -> Optional.ofNullable(saved));
        when(records.save(any(RentRecord.class))).thenAnswer(i -> {
            saved = i.getArgument(0);
            if (saved.getId() == null) saved.setId(500L);
            return saved;
        });
        when(sms.send(anyString(), anyString())).thenReturn(true);
    }

    static long anyLong() { return org.mockito.ArgumentMatchers.anyLong(); }

    RentRecord unpaid() {
        return service.createMonthlyRecords(TENANCY, "2026-12").orElseThrow();
    }

    @Test
    void createsTheMonthlyRecordFromTheFlatRentOnlyOnce() {
        var first = unpaid();
        assertEquals(new BigDecimal("12000"), first.getAmount());
        assertEquals("2026-12", first.getMonth());
        unpaid();
        verify(records, times(1)).save(any(RentRecord.class));
    }

    @Test
    void noRecordForATenancyThatIsNotApproved() {
        tenancy.setStatus(TenancyStatus.REQUESTED);
        assertTrue(service.createMonthlyRecords(TENANCY, "2026-12").isEmpty());
        verify(records, never()).save(any(RentRecord.class));
    }

    @Test
    void thisMonthListsApprovedTenantsAndCountsWhatIsDue() {
        var view = service.thisMonth(LANDLORD);
        assertEquals("2026-12", view.month());
        assertEquals(1, view.due());
        assertEquals(1, view.tenants());
        assertEquals(BigDecimal.ZERO, view.collected());
        assertEquals("Nadia", view.rows().get(0).tenantName());
        assertEquals("A1", view.rows().get(0).flatLabel());
    }

    @Test
    void markPaidSetsTodayAndTextsAReceipt() {
        var r = unpaid();
        when(records.findById(500L)).thenReturn(Optional.of(r));
        assertEquals(PaidOutcome.PAID, service.markPaid(LANDLORD, 500L));
        assertEquals(LocalDate.of(2026, 12, 15), r.getPaidOn());
        verify(sms).send(TENANT_PHONE, "Rent received: BDT 12,000 for 2026-12. Thank you. - Bari360");
        assertEquals(BigDecimal.valueOf(12000), service.thisMonth(LANDLORD).collected());
    }

    @Test
    void markPaidTwiceSendsOneReceipt() {
        var r = unpaid();
        when(records.findById(500L)).thenReturn(Optional.of(r));
        service.markPaid(LANDLORD, 500L);
        assertEquals(PaidOutcome.ALREADY_PAID, service.markPaid(LANDLORD, 500L));
        verify(sms, times(1)).send(anyString(), anyString());
    }

    @Test
    void anotherLandlordCannotMarkItPaid() {
        var r = unpaid();
        when(records.findById(500L)).thenReturn(Optional.of(r));
        assertEquals(PaidOutcome.NOT_FOUND, service.markPaid(OTHER, 500L));
        assertNull(r.getPaidOn());
        verifyNoInteractions(sms);
    }

    @Test
    void aFailingReceiptSmsStillLeavesTheRentPaid() {
        var r = unpaid();
        when(records.findById(500L)).thenReturn(Optional.of(r));
        when(sms.send(anyString(), anyString())).thenThrow(new IllegalStateException("boom"));
        assertEquals(PaidOutcome.PAID, service.markPaid(LANDLORD, 500L));
        assertNotNull(r.getPaidOn());
    }

    @Test
    void remindTextsTheTenantWhenRentIsDue() {
        assertEquals(ReminderOutcome.SENT, service.remind(LANDLORD, TENANCY));
        verify(sms).send(TENANT_PHONE, "Rent reminder: BDT 12,000 for 2026-12 is due. - Bari360");
    }

    @Test
    void remindReportsAFailedSmsInsteadOfThrowing() {
        when(sms.send(anyString(), anyString())).thenReturn(false);
        assertEquals(ReminderOutcome.SMS_FAILED, service.remind(LANDLORD, TENANCY));
    }

    @Test
    void remindSendsNothingWhenPaidOrNotYours() {
        unpaid().setPaidOn(LocalDate.of(2026, 12, 2));
        assertEquals(ReminderOutcome.NOTHING_DUE, service.remind(LANDLORD, TENANCY));
        assertEquals(ReminderOutcome.NOT_FOUND, service.remind(OTHER, TENANCY));
        verifyNoInteractions(sms);
    }

    @Test
    void tenantHistoryShowsTheirMonthsNewestFirst() {
        var dec = new RentRecord();
        dec.setMonth("2026-12");
        dec.setAmount(new BigDecimal("12000"));
        var nov = new RentRecord();
        nov.setMonth("2026-11");
        nov.setAmount(new BigDecimal("12000"));
        nov.setPaidOn(LocalDate.of(2026, 11, 5));
        when(records.findByTenancyId(TENANCY)).thenReturn(List.of(nov, dec));

        var rows = service.historyFor(TENANT);
        assertEquals(List.of("2026-12", "2026-11"), rows.stream().map(TenantRentRow::month).toList());
        assertFalse(rows.get(0).paid());
        assertTrue(rows.get(1).paid());
        assertEquals("5 Nov 2026", rows.get(1).paidOn());
    }
}
