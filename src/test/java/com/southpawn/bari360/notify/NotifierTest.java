package com.southpawn.bari360.notify;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.applink.SmsSender;
import com.southpawn.bari360.applink.Subscription;
import com.southpawn.bari360.applink.SubscriptionRepository;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class NotifierTest {
    static final String ID = "tel:Zm9v+/=:banglalink";
    SubscriptionRepository subs = mock(SubscriptionRepository.class);
    SmsSender main = mock(SmsSender.class);
    SmsSender alertsSender = mock(SmsSender.class);
    @SuppressWarnings("unchecked")
    ObjectProvider<AlertsSmsSender> alerts = mock(ObjectProvider.class);
    SmsNotifier sms = new SmsNotifier(subs, main, alerts);

    User user() {
        var u = new User();
        u.setId(5L);
        u.setPhone("8801712345678");
        return u;
    }

    Subscription sub(String status, String appKey, String id) {
        var s = new Subscription();
        s.setLandlordId(5L);
        s.setStatus(status);
        s.setAppKey(appKey);
        s.setSubscriberId(id);
        return s;
    }

    @Test
    void smsGoesOnlyToARegisteredSubscriberAndUsesTheStoredOpaqueId() {
        when(subs.findById(5L)).thenReturn(Optional.of(sub("REGISTERED", "MAIN", ID)));
        when(main.send(ID, "hello")).thenReturn(true);
        assertTrue(sms.deliver(user(), "hello", null));
        verify(main).send(ID, "hello");
    }

    @Test
    void everyoneElseIsSkippedSilently() {
        when(subs.findById(5L)).thenReturn(Optional.empty());
        assertFalse(sms.deliver(user(), "hello", null));
        for (String status : new String[]{"UNREGISTERED", "TEMPORARY_BLOCKED", "INITIAL", null}) {
            when(subs.findById(5L)).thenReturn(Optional.of(sub(status, "MAIN", ID)));
            assertFalse(sms.deliver(user(), "hello", null), String.valueOf(status));
        }
        when(subs.findById(5L)).thenReturn(Optional.of(sub("REGISTERED", "MAIN", null))); // never bound
        assertFalse(sms.deliver(user(), "hello", null));
        verifyNoInteractions(main);
    }

    @Test
    void anAlertsSubscriberIsTextedThroughTheAlertsAppOrNotAtAllWhenItIsDisabled() {
        when(subs.findById(5L)).thenReturn(Optional.of(sub("REGISTERED", "ALERTS", ID)));
        when(alerts.getIfAvailable()).thenReturn(null);
        assertFalse(sms.deliver(user(), "hi", null));
        verifyNoInteractions(main);
    }

    @Test
    void inAppIsAlwaysStored() {
        var repo = mock(NotificationRepository.class);
        assertTrue(new InAppNotifier(repo).deliver(user(), "hello", "/jobs/1"));
        verify(repo).save(argThat(n -> n.getUserId().equals(5L) && n.getText().equals("hello")
                && "/jobs/1".equals(n.getLink()) && !n.isReadFlag()));
    }

    @Test
    void theCompositeUsesEveryChannelAndSurvivesOneFailing() {
        var users = mock(UserRepository.class);
        when(users.findByPhone("8801712345678")).thenReturn(Optional.of(user()));
        NotificationChannel boom = (u, t, l) -> { throw new IllegalStateException("x"); };
        NotificationChannel inApp = mock(NotificationChannel.class);
        when(inApp.deliver(any(), anyString(), any())).thenReturn(true);
        var n = new CompositeNotifier(users, List.of(boom, inApp));
        assertTrue(n.notify("8801712345678", "hello", "/x"));
        verify(inApp).deliver(any(User.class), eq("hello"), eq("/x"));
    }

    @Test
    void anUnknownOrMissingNumberDeliversNothingAndNeverThrows() {
        var users = mock(UserRepository.class);
        when(users.findByPhone(anyString())).thenReturn(Optional.empty());
        var inApp = mock(NotificationChannel.class);
        var n = new CompositeNotifier(users, List.of(inApp));
        assertFalse(n.notify("8801700000000", "x", null));
        assertFalse(n.notify(null, "x", null));
        verifyNoInteractions(inApp);
    }
}
