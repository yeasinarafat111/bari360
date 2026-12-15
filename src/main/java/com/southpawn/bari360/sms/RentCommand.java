package com.southpawn.bari360.sms;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.rent.RentService;
import org.springframework.stereotype.Component;

/** "bari360 rent": a tenant gets this month's rent status. */
@Component
public class RentCommand implements SmsCommand {

    private final RentService rent;

    public RentCommand(RentService rent) {
        this.rent = rent;
    }

    @Override
    public String name() {
        return "rent";
    }

    @Override
    public String reply(User sender) {
        if (sender.getRole() != Role.TENANT) return MessageTemplates.tenantsOnly();
        return rent.currentFor(sender.getId())
                .map(r -> MessageTemplates.rentStatus(r.month(), r.amount(), r.paidOn()))
                .orElseGet(MessageTemplates::noHomeYet);
    }
}
