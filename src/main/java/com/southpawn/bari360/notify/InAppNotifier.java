package com.southpawn.bari360.notify;

import com.southpawn.bari360.auth.User;
import org.springframework.stereotype.Component;

/** The in-app channel: always delivered, whatever the person's SMS subscription. */
@Component
public class InAppNotifier implements NotificationChannel {
    private final NotificationRepository repo;

    public InAppNotifier(NotificationRepository repo) {
        this.repo = repo;
    }

    @Override
    public boolean deliver(User recipient, String text, String link) {
        var n = new Notification();
        n.setUserId(recipient.getId());
        n.setText(text.length() > 500 ? text.substring(0, 500) : text);
        n.setLink(link);
        repo.save(n);
        return true;
    }
}
