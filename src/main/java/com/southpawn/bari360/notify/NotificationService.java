package com.southpawn.bari360.notify;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Reading and marking a person's in-app notifications. Each user only ever sees their own. */
@Service
public class NotificationService {
    static final int PAGE = 50;
    private final NotificationRepository repo;

    public NotificationService(NotificationRepository repo) {
        this.repo = repo;
    }

    @Transactional(readOnly = true)
    public long unread(Long userId) {
        return userId == null ? 0 : repo.countByUserIdAndReadFlagFalse(userId);
    }

    @Transactional(readOnly = true)
    public List<Notification> latest(Long userId) {
        return repo.findByUserIdOrderByCreatedAtDescIdDesc(userId, PageRequest.of(0, PAGE));
    }

    /** Marks one as read; false when it does not exist or belongs to someone else. */
    @Transactional
    public boolean markRead(Long userId, Long id) {
        var n = repo.findById(id).filter(x -> x.getUserId().equals(userId));
        n.ifPresent(x -> x.setReadFlag(true));
        return n.isPresent();
    }

    @Transactional
    public int markAllRead(Long userId) {
        return repo.markAllRead(userId);
    }
}
