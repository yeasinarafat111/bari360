package com.southpawn.bari360.tenancy;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.building.*;
import com.southpawn.bari360.tenancy.TenancyViews.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TenancyServiceTest {
    @Mock BuildingRepository buildings;
    @Mock FlatRepository flats;
    @Mock TenancyRepository tenancies;
    @Mock UserRepository users;
    @Mock TenancyEventListener listener;

    TenancyService service;
    Building building;
    Flat flat;
    User landlord, tenant;

    @BeforeEach
    void setUp() {
        service = new TenancyService(buildings, flats, tenancies, users, List.of(listener));
        landlord = user(1L, "8801700000001");
        tenant = user(2L, "8801700000002");
        building = new Building();
        building.setId(10L);
        building.setOwnerId(1L);
        building.setName("Sky Villa");
        building.setBariCode("12345678");
        flat = new Flat();
        flat.setId(20L);
        flat.setBuildingId(10L);
        flat.setLabel("3A");
        flat.setMonthlyRent(new BigDecimal("15000"));
        when(flats.findById(20L)).thenReturn(Optional.of(flat));
        when(flats.findByBuildingId(10L)).thenReturn(List.of(flat));
        when(buildings.findById(10L)).thenReturn(Optional.of(building));
        when(users.findById(1L)).thenReturn(Optional.of(landlord));
        when(users.findById(2L)).thenReturn(Optional.of(tenant));
        when(tenancies.findByFlatId(20L)).thenReturn(List.of());
        when(tenancies.findByTenantId(2L)).thenReturn(List.of());
    }

    private User user(Long id, String phone) {
        User u = new User();
        u.setId(id);
        u.setPhone(phone);
        u.setName("U" + id);
        u.setEmail("u" + id + "@mail.com");
        return u;
    }

    private Tenancy tenancy(Long id, TenancyStatus status) {
        Tenancy t = new Tenancy();
        t.setId(id);
        t.setFlatId(20L);
        t.setTenantId(2L);
        t.setStatus(status);
        return t;
    }

    // ---- search
    @Test
    void searchByBariCode() {
        when(buildings.findByBariCode("12345678")).thenReturn(Optional.of(building));
        List<BuildingMatch> r = service.search(" 12345678 ");
        assertEquals(1, r.size());
        assertEquals("Sky Villa", r.get(0).name());
        assertTrue(r.get(0).flats().get(0).available());
    }

    @Test
    void searchByPhoneLocalAndInternationalFormat() {
        when(users.findByPhone("8801700000001")).thenReturn(Optional.of(landlord));
        when(buildings.findByOwnerId(1L)).thenReturn(List.of(building));
        assertEquals(1, service.search("01700000001").size());
        assertEquals(1, service.search("8801700000001").size());
        assertEquals(1, service.search("+8801700000001").size());
    }

    @Test
    void searchByEmail() {
        when(users.findByEmail("u1@mail.com")).thenReturn(Optional.of(landlord));
        when(buildings.findByOwnerId(1L)).thenReturn(List.of(building));
        assertEquals(1, service.search("u1@mail.com").size());
    }

    @Test
    void searchWithNothingUsefulFindsNothing() {
        assertTrue(service.search("hello").isEmpty());
        assertTrue(service.search("  ").isEmpty());
        assertTrue(service.search(null).isEmpty());
        when(buildings.findByBariCode("00000000")).thenReturn(Optional.empty());
        assertTrue(service.search("00000000").isEmpty());
    }

    @Test
    void searchMarksFlatWithActiveTenancyAsUnavailable() {
        when(buildings.findByBariCode("12345678")).thenReturn(Optional.of(building));
        when(tenancies.findByFlatId(20L)).thenReturn(List.of(tenancy(5L, TenancyStatus.REQUESTED)));
        assertFalse(service.search("12345678").get(0).flats().get(0).available());
    }

    // ---- request
    @Test
    void requestFlatSavesAndFiresRequestedEvent() {
        assertEquals(RequestOutcome.SENT, service.requestFlat(2L, 20L));
        verify(tenancies).save(any(Tenancy.class));
        ArgumentCaptor<TenancyEvent> ev = ArgumentCaptor.forClass(TenancyEvent.class);
        verify(listener).onRequested(ev.capture());
        assertEquals("8801700000002", ev.getValue().tenantPhone());
        assertEquals("8801700000001", ev.getValue().landlordPhone());
        assertEquals("Sky Villa", ev.getValue().buildingName());
        assertEquals("3A", ev.getValue().flatLabel());
        assertEquals(new BigDecimal("15000"), ev.getValue().monthlyRent());
        verify(listener, never()).onApproved(any());
    }

    @Test
    void requestUnknownFlat() {
        assertEquals(RequestOutcome.NO_SUCH_FLAT, service.requestFlat(2L, 99L));
        assertEquals(RequestOutcome.NO_SUCH_FLAT, service.requestFlat(2L, null));
        verifyNoInteractions(listener);
    }

    @Test
    void tenantMayHaveOnlyOneActiveTenancy() {
        when(tenancies.findByTenantId(2L)).thenReturn(List.of(tenancy(5L, TenancyStatus.APPROVED)));
        assertEquals(RequestOutcome.ALREADY_HAS_TENANCY, service.requestFlat(2L, 20L));
        verify(tenancies, never()).save(any());
        verifyNoInteractions(listener);
    }

    @Test
    void rejectedOrEndedTenancyDoesNotBlockNewRequest() {
        when(tenancies.findByTenantId(2L)).thenReturn(List.of(
                tenancy(5L, TenancyStatus.REJECTED), tenancy(6L, TenancyStatus.ENDED)));
        assertEquals(RequestOutcome.SENT, service.requestFlat(2L, 20L));
    }

    @Test
    void takenFlatCannotBeRequested() {
        User other = user(3L, "8801700000003");
        Tenancy theirs = tenancy(7L, TenancyStatus.REQUESTED);
        theirs.setTenantId(other.getId());
        when(tenancies.findByFlatId(20L)).thenReturn(List.of(theirs));
        assertEquals(RequestOutcome.FLAT_TAKEN, service.requestFlat(2L, 20L));
        verifyNoInteractions(listener);
    }

    // ---- decide
    @Test
    void ownerApprovesAndEventFires() {
        Tenancy t = tenancy(5L, TenancyStatus.REQUESTED);
        when(tenancies.findById(5L)).thenReturn(Optional.of(t));
        when(tenancies.findByFlatId(20L)).thenReturn(List.of(t));
        assertEquals(DecisionOutcome.APPROVED, service.decide(1L, 5L, true));
        assertEquals(TenancyStatus.APPROVED, t.getStatus());
        assertNotNull(t.getApprovedAt());
        verify(listener).onApproved(any(TenancyEvent.class));
        verify(listener, never()).onRejected(any());
    }

    @Test
    void ownerRejectsAndEventFires() {
        Tenancy t = tenancy(5L, TenancyStatus.REQUESTED);
        when(tenancies.findById(5L)).thenReturn(Optional.of(t));
        assertEquals(DecisionOutcome.REJECTED, service.decide(1L, 5L, false));
        assertEquals(TenancyStatus.REJECTED, t.getStatus());
        verify(listener).onRejected(any(TenancyEvent.class));
        verify(listener, never()).onApproved(any());
    }

    @Test
    void onlyOwnerCanDecide() {
        Tenancy t = tenancy(5L, TenancyStatus.REQUESTED);
        when(tenancies.findById(5L)).thenReturn(Optional.of(t));
        assertEquals(DecisionOutcome.NOT_FOUND, service.decide(99L, 5L, true));
        assertEquals(TenancyStatus.REQUESTED, t.getStatus());
        verifyNoInteractions(listener);
    }

    @Test
    void unknownTenancy() {
        when(tenancies.findById(5L)).thenReturn(Optional.empty());
        assertEquals(DecisionOutcome.NOT_FOUND, service.decide(1L, 5L, true));
    }

    @Test
    void onlyRequestedCanChange() {
        for (TenancyStatus s : List.of(TenancyStatus.APPROVED, TenancyStatus.REJECTED, TenancyStatus.ENDED)) {
            Tenancy t = tenancy(5L, s);
            when(tenancies.findById(5L)).thenReturn(Optional.of(t));
            assertEquals(DecisionOutcome.NOT_PENDING, service.decide(1L, 5L, true));
            assertEquals(DecisionOutcome.NOT_PENDING, service.decide(1L, 5L, false));
            assertEquals(s, t.getStatus());
        }
        verifyNoInteractions(listener);
    }

    @Test
    void cannotApproveWhenFlatAlreadyHasApprovedTenant() {
        Tenancy pending = tenancy(5L, TenancyStatus.REQUESTED);
        Tenancy approved = tenancy(6L, TenancyStatus.APPROVED);
        when(tenancies.findById(5L)).thenReturn(Optional.of(pending));
        when(tenancies.findByFlatId(20L)).thenReturn(List.of(pending, approved));
        assertEquals(DecisionOutcome.FLAT_TAKEN, service.decide(1L, 5L, true));
        assertEquals(TenancyStatus.REQUESTED, pending.getStatus());
        verifyNoInteractions(listener);
    }

    // ---- robustness and home
    @Test
    void failingListenerDoesNotBreakRequest() {
        doThrow(new IllegalStateException("sms down")).when(listener).onRequested(any());
        assertEquals(RequestOutcome.SENT, service.requestFlat(2L, 20L));
    }

    @Test
    void allListenersAreNotifiedEvenIfOneFails() {
        TenancyEventListener second = mock(TenancyEventListener.class);
        service = new TenancyService(buildings, flats, tenancies, users, List.of(listener, second));
        doThrow(new IllegalStateException("x")).when(listener).onRequested(any());
        service.requestFlat(2L, 20L);
        verify(second).onRequested(any());
    }

    @Test
    void landlordContactHiddenUntilApproved() {
        Tenancy t = tenancy(5L, TenancyStatus.REQUESTED);
        when(tenancies.findByTenantId(2L)).thenReturn(List.of(t));
        TenantHome pendingHome = service.homeFor(2L).orElseThrow();
        assertNull(pendingHome.landlordPhone());
        assertFalse(pendingHome.approved());

        t.setStatus(TenancyStatus.APPROVED);
        TenantHome approvedHome = service.homeFor(2L).orElseThrow();
        assertEquals("8801700000001", approvedHome.landlordPhone());
    }
}
