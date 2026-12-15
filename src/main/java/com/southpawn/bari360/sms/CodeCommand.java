package com.southpawn.bari360.sms;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.building.Building;
import com.southpawn.bari360.building.BuildingRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** "bari360 code": a landlord gets the name and Bari Code of each of their buildings. */
@Component
public class CodeCommand implements SmsCommand {

    private final BuildingRepository buildings;

    public CodeCommand(BuildingRepository buildings) {
        this.buildings = buildings;
    }

    @Override
    public String name() {
        return "code";
    }

    @Override
    public String reply(User sender) {
        if (sender.getRole() != Role.LANDLORD) return MessageTemplates.landlordsOnly();
        Map<String, String> codes = new LinkedHashMap<>();
        for (Building b : buildings.findByOwnerId(sender.getId())) codes.put(b.getName(), b.getBariCode());
        return codes.isEmpty() ? MessageTemplates.noBuildingYet() : MessageTemplates.bariCodes(codes);
    }
}
