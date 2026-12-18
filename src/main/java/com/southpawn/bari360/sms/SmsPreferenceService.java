package com.southpawn.bari360.sms;

import com.southpawn.bari360.applink.SmsOptOutRegistry;
import java.time.Clock;
import org.springframework.stereotype.Service;

/** "bari360 stop" and "bari360 start": whether a number gets non-essential SMS. Both are idempotent. */
@Service
public class SmsPreferenceService implements SmsOptOutRegistry {

    private final SmsOptOutRepository optOuts;
    private final Clock clock;

    public SmsPreferenceService(SmsOptOutRepository optOuts, Clock clock) {
        this.optOuts = optOuts;
        this.clock = clock;
    }

    @Override
    public boolean isOptedOut(String phone) {
        return phone != null && optOuts.existsById(phone);
    }

    public void optOut(String phone) {
        if (!optOuts.existsById(phone)) optOuts.save(new SmsOptOut(phone, clock.instant()));
    }

    public void optIn(String phone) {
        optOuts.deleteById(phone);
    }
}
