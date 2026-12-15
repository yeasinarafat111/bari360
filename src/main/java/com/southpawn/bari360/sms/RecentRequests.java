package com.southpawn.bari360.sms;

import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Remembers the last request ids so a replayed inbound SMS is not answered (and paid for) twice. */
@Component
public class RecentRequests {

    private static final int CAPACITY = 2000;
    private final Set<String> seen = new LinkedHashSet<>();

    /** True the first time this id is seen. A missing id is always treated as new. */
    public synchronized boolean firstTime(String requestId) {
        if (requestId == null || requestId.isBlank()) return true;
        if (!seen.add(requestId)) return false;
        if (seen.size() > CAPACITY) {
            Iterator<String> oldest = seen.iterator();
            oldest.next();
            oldest.remove();
        }
        return true;
    }
}
