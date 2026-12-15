package com.southpawn.bari360;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.southpawn.bari360.auth.*;
import com.southpawn.bari360.building.*;
import com.southpawn.bari360.tenancy.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TenancyPagesTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired BuildingRepository buildings;
    @Autowired FlatRepository flats;
    @Autowired TenancyRepository tenancies;

    User landlord, tenant;
    Flat flat;
    MockHttpSession landlordSession, tenantSession;

    private User user(String phone, String name, Role role) {
        User u = new User();
        u.setPhone(phone);
        u.setName(name);
        u.setRole(role);
        return users.save(u);
    }

    private MockHttpSession session(User u) {
        MockHttpSession s = new MockHttpSession();
        s.setAttribute(SessionUser.KEY, new SessionUser(u.getId(), u.getPhone(), u.getRole()));
        return s;
    }

    @BeforeEach
    void setUp() {
        landlord = user("8801911000001", "Lina Landlord", Role.LANDLORD);
        tenant = user("8801911000002", "Tahir Tenant", Role.TENANT);
        Building b = new Building();
        b.setOwnerId(landlord.getId());
        b.setName("Sky Villa");
        b.setLat(23.8);
        b.setLng(90.4);
        b.setBariCode("98765432");
        buildings.save(b);
        flat = new Flat();
        flat.setBuildingId(b.getId());
        flat.setLabel("4C");
        flat.setMonthlyRent(new BigDecimal("15000"));
        flats.save(flat);
        landlordSession = session(landlord);
        tenantSession = session(tenant);
    }

    @Test
    void findPage() throws Exception {
        mvc.perform(get("/tenancy/find").session(tenantSession)).andExpect(status().isOk());
        mvc.perform(get("/tenancy/find").param("q", "98765432").session(tenantSession))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Sky Villa")))
                .andExpect(content().string(containsString("Request this flat")));
        mvc.perform(get("/tenancy/find").param("q", "01911000001").session(tenantSession))
                .andExpect(content().string(containsString("Sky Villa")));
        mvc.perform(get("/tenancy/find").param("q", "11111111").session(tenantSession))
                .andExpect(content().string(containsString("No building found")));
        mvc.perform(get("/tenancy/find").param("q", " ").session(tenantSession))
                .andExpect(content().string(containsString("Enter a Bari Code")));
        mvc.perform(get("/tenancy/find")).andExpect(status().is3xxRedirection());
    }

    @Test
    void requestApproveAndTenantHome() throws Exception {
        mvc.perform(get("/me").session(tenantSession)).andExpect(content().string(containsString("No building yet")));

        mvc.perform(post("/tenancy/request").param("flatId", flat.getId().toString()).session(tenantSession))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("toastOk"));
        assertEquals(1, tenancies.findByTenantId(tenant.getId()).size());
        // second request is refused
        mvc.perform(post("/tenancy/request").param("flatId", flat.getId().toString()).session(tenantSession))
                .andExpect(flash().attributeExists("toastError"));
        mvc.perform(post("/tenancy/request").session(tenantSession)).andExpect(flash().attributeExists("toastError"));
        mvc.perform(post("/tenancy/request").param("flatId", "1").session(landlordSession))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));

        mvc.perform(get("/me").session(tenantSession))
                .andExpect(content().string(containsString("Waiting for approval")))
                .andExpect(content().string(not(containsString("8801911000001"))));

        mvc.perform(get("/tenancy/requests").session(landlordSession))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Tahir Tenant")));
        Long id = tenancies.findByTenantId(tenant.getId()).get(0).getId();
        mvc.perform(post("/tenancy/" + id + "/approve").session(landlordSession))
                .andExpect(redirectedUrl("/tenancy/requests")).andExpect(flash().attributeExists("toastOk"));
        assertEquals(TenancyStatus.APPROVED, tenancies.findById(id).orElseThrow().getStatus());
        mvc.perform(post("/tenancy/" + id + "/approve").session(landlordSession))
                .andExpect(flash().attributeExists("toastError"));

        mvc.perform(get("/me").session(tenantSession))
                .andExpect(content().string(containsString("8801911000001")))
                .andExpect(content().string(containsString("Lina Landlord")));
    }

    @Test
    void reject() throws Exception {
        Tenancy t = new Tenancy();
        t.setFlatId(flat.getId());
        t.setTenantId(tenant.getId());
        tenancies.save(t);
        // another landlord cannot decide
        MockHttpSession other = session(user("8801911000003", "Other", Role.LANDLORD));
        mvc.perform(post("/tenancy/" + t.getId() + "/reject").session(other)).andExpect(flash().attributeExists("toastError"));
        mvc.perform(post("/tenancy/" + t.getId() + "/reject").session(landlordSession)).andExpect(flash().attributeExists("toastOk"));
        assertEquals(TenancyStatus.REJECTED, tenancies.findById(t.getId()).orElseThrow().getStatus());
        mvc.perform(get("/tenancy/requests").session(landlordSession)).andExpect(content().string(containsString("Rejected")));
    }

    @Test
    void emptyRequestsPage() throws Exception {
        MockHttpSession fresh = session(user("8801911000004", "New", Role.LANDLORD));
        mvc.perform(get("/tenancy/requests").session(fresh)).andExpect(content().string(containsString("No requests yet")));
        mvc.perform(get("/tenancy/requests").session(tenantSession)).andExpect(status().is3xxRedirection());
    }
}
