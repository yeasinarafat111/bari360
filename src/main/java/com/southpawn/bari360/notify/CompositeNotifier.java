package com.southpawn.bari360.notify;

import com.southpawn.bari360.auth.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/** Sends through every channel (in-app always, SMS only to subscribed people). One failing channel does not stop the others. */
@Service
public class CompositeNotifier implements Notifier {
    private static final Logger log = LoggerFactory.getLogger(CompositeNotifier.class);
    private final UserRepository users;
    private final List<NotificationChannel> channels;

    public CompositeNotifier(UserRepository users, List<NotificationChannel> channels) {
        this.users = users;
        this.channels = channels;
    }

    @Override
    public boolean notify(String phone, String text, String link) {
        if (phone == null || text == null) return false;
        var user = users.findByPhone(phone);
        if (user.isEmpty()) {
            log.info("notification skipped: no account for this number");
            return false;
        }
        boolean any = false;
        for (var channel : channels) {
            try {
                any |= channel.deliver(user.get(), text, link);
            } catch (RuntimeException e) {
                log.warn("notification channel {} failed: {}", channel.getClass().getSimpleName(), e.getClass().getSimpleName());
            }
        }
        return any;
    }
}
