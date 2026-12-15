package com.southpawn.bari360.sms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.building.Building;
import com.southpawn.bari360.building.BuildingRepository;
import com.southpawn.bari360.rent.RentService;
import com.southpawn.bari360.rent.RentViews.TenantRentRow;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SmsCommandsTest {

    BuildingRepository buildings = mock(BuildingRepository.class);
    RentService rent = mock(RentService.class);
    CodeCommand code = new CodeCommand(buildings);
    RentCommand rentCommand = new RentCommand(rent);

    static User user(long id, Role role) {
        var u = new User();
        u.setId(id);
        u.setRole(role);
        return u;
    }

    static Building building(String name, String code) {
        var b = new Building();
        b.setName(name);
        b.setBariCode(code);
        return b;
    }

    @Test
    void codeGivesALandlordTheirBuildingAndBariCode() {
        when(buildings.findByOwnerId(1L)).thenReturn(List.of(building("Rahman Villa", "12345678")));
        assertEquals("Your Bari Code: 12345678 (Rahman Villa)", code.reply(user(1, Role.LANDLORD)));
    }

    @Test
    void codeListsEveryBuildingWhenThereAreSeveral() {
        when(buildings.findByOwnerId(1L)).thenReturn(List.of(building("Rahman Villa", "12345678"), building("Annex", "87654321")));
        assertEquals("Your Bari Codes: Rahman Villa 12345678; Annex 87654321", code.reply(user(1, Role.LANDLORD)));
    }

    @Test
    void codeForALandlordWithoutABuildingSaysSo() {
        when(buildings.findByOwnerId(1L)).thenReturn(List.of());
        assertEquals(MessageTemplates.noBuildingYet(), code.reply(user(1, Role.LANDLORD)));
    }

    @Test
    void codeIsRefusedForNonLandlordsWithoutTouchingData() {
        assertEquals(MessageTemplates.landlordsOnly(), code.reply(user(2, Role.TENANT)));
        verifyNoInteractions(buildings);
    }

    @Test
    void rentTellsATenantIfThisMonthIsDueOrPaid() {
        when(rent.currentFor(2L)).thenReturn(Optional.of(new TenantRentRow("2026-12", new BigDecimal("15000"), false, null)));
        assertEquals("Rent for 2026-12: BDT 15,000 is due.", rentCommand.reply(user(2, Role.TENANT)));
        when(rent.currentFor(2L)).thenReturn(Optional.of(new TenantRentRow("2026-12", new BigDecimal("15000"), true, "5 Dec 2026")));
        assertEquals("Rent for 2026-12: BDT 15,000 was paid on 5 Dec 2026. Thank you.", rentCommand.reply(user(2, Role.TENANT)));
    }

    @Test
    void rentForATenantWithoutAnApprovedFlatSaysSo() {
        when(rent.currentFor(2L)).thenReturn(Optional.empty());
        assertEquals(MessageTemplates.noHomeYet(), rentCommand.reply(user(2, Role.TENANT)));
    }

    @Test
    void rentIsRefusedForNonTenants() {
        assertEquals(MessageTemplates.tenantsOnly(), rentCommand.reply(user(1, Role.LANDLORD)));
        verifyNoInteractions(rent);
    }

    @Test
    void helpListsTheCommands() {
        assertEquals(MessageTemplates.helpText(), new HelpCommand().reply(user(1, Role.LANDLORD)));
    }

    @Test
    void recentRequestsForgetsTheOldestPastItsCapacity() {
        var recent = new RecentRequests();
        for (int i = 0; i < 2001; i++) recent.firstTime("id" + i);
        assertEquals(true, recent.firstTime("id0"));      // evicted, so new again
        assertEquals(false, recent.firstTime("id2000"));  // still remembered
        assertEquals(true, recent.firstTime(null));
    }
}
