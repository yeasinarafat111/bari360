package com.southpawn.bari360.sms;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.applink.SubscriptionService;
import com.southpawn.bari360.applink.SubscriptionService.StopResult;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import org.junit.jupiter.api.Test;

class UnsubCommandTest {

    static final String PHONE = "8801712345678";

    SmsPreferenceService prefs = mock(SmsPreferenceService.class);
    SubscriptionService plans = mock(SubscriptionService.class);
    UnsubCommand unsub = new UnsubCommand(prefs, plans);

    static User user(Long id, Role role) {
        var u = new User();
        u.setId(id);
        u.setPhone(PHONE);
        u.setSubscriberId(PHONE);
        u.setRole(role);
        return u;
    }

    @Test
    void aLandlordGetsTextsOffAndThePlanUnsubscribed() {
        when(plans.stopPlan(1L)).thenReturn(StopResult.STOPPED);
        assertEquals(MessageTemplates.planStoppedAndOptedOut(), unsub.reply(user(1L, Role.LANDLORD)));
        verify(prefs).optOut(PHONE);
        verify(plans).stopPlan(1L);
    }

    @Test
    void ifApplinkFailsTheTextsAreStillOffAndTheReplySaysToTryAgain() {
        when(plans.stopPlan(1L)).thenReturn(StopResult.FAILED);
        assertEquals(MessageTemplates.planStopFailed(), unsub.reply(user(1L, Role.LANDLORD)));
        verify(prefs).optOut(PHONE);
    }

    @Test
    void tenantsTechniciansAndUnknownNumbersOnlyGetTextsOff() {
        assertEquals(MessageTemplates.optedOut(), unsub.reply(user(2L, Role.TENANT)));
        assertEquals(MessageTemplates.optedOut(), unsub.reply(user(3L, Role.TECHNICIAN)));
        assertEquals(MessageTemplates.optedOut(), unsub.reply(user(null, Role.TENANT))); // number that never signed up
        verifyNoInteractions(plans);
        verify(prefs, times(3)).optOut(PHONE);
    }

    @Test
    void answersToUnsubAndUnsubscribeForEveryone() {
        assertEquals(java.util.List.of("unsub", "unsubscribe"), unsub.names());
        assertTrue(unsub.openToUnknown());
    }
}
