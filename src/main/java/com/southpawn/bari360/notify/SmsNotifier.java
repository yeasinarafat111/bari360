package com.southpawn.bari360.notify;

import com.southpawn.bari360.applink.SmsSender;
import com.southpawn.bari360.applink.Subscription;
import com.southpawn.bari360.applink.SubscriptionRepository;
import com.southpawn.bari360.auth.User;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * The SMS channel. Applink only delivers MT SMS to numbers subscribed to the sending app, so it sends only when the
 * local mirror says this person is REGISTERED, addressed by the stored (opaque) subscriberId, through the app they
 * subscribed to. Anyone else is skipped silently: they still get the in-app notification.
 */
@Component
public class SmsNotifier implements NotificationChannel {
    static final Set<String> USABLE = Set.of("REGISTERED", "TRIAL");
    private final SubscriptionRepository subscriptions;
    private final SmsSender main;
    private final ObjectProvider<AlertsSmsSender> alerts;

    public SmsNotifier(SubscriptionRepository subscriptions, SmsSender main, ObjectProvider<AlertsSmsSender> alerts) {
        this.subscriptions = subscriptions;
        this.main = main;
        this.alerts = alerts;
    }

    @Override
    public boolean deliver(User recipient, String text, String link) {
        Subscription sub = subscriptions.findById(recipient.getId()).orElse(null);
        if (sub == null || sub.getSubscriberId() == null || sub.getStatus() == null
                || !USABLE.contains(sub.getStatus())) return false;
        SmsSender sender = "ALERTS".equals(sub.getAppKey()) ? alerts.getIfAvailable() : main;
        if (sender == null) return false;
        return SmsSender.quietly(sender, sub.getSubscriberId(), text);
    }
}
