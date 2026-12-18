package com.southpawn.bari360.applink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.applink.PlanAccessService.Access;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PlanAccessServiceTest {

    SubscriptionRepository repo = mock(SubscriptionRepository.class);
    PlanAccessService service = new PlanAccessService(repo);

    private void mirror(String status) {
        var s = new Subscription();
        s.setStatus(status);
        when(repo.findById(1L)).thenReturn(Optional.of(s));
    }

    @Test
    void registeredAndTrialAreAllowed() {
        mirror("REGISTERED");
        assertEquals(Access.ALLOWED, service.accessFor(1L));
        mirror("TRIAL");
        assertEquals(Access.ALLOWED, service.accessFor(1L));
    }

    @Test
    void temporaryBlockedIsBlocked() {
        mirror("TEMPORARY_BLOCKED");
        assertEquals(Access.BLOCKED, service.accessFor(1L));
    }

    @Test
    void everyOtherStatusNeedsAPlan() {
        for (String status : new String[]{"INITIAL", "REG_PENDING", "UNREGISTERED", null}) {
            mirror(status);
            assertEquals(Access.NEEDS_PLAN, service.accessFor(1L), String.valueOf(status));
        }
    }

    @Test
    void noRowNeedsAPlan() {
        when(repo.findById(1L)).thenReturn(Optional.empty());
        assertEquals(Access.NEEDS_PLAN, service.accessFor(1L));
    }

    @Test
    void readsOnlyTheLocalTable() {
        // The constructor takes no ApplinkClient: an entitlement check cannot reach Applink.
        assertEquals(1, PlanAccessService.class.getConstructors()[0].getParameterCount());
    }
}
