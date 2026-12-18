package com.southpawn.bari360.seed;

import static org.junit.jupiter.api.Assertions.*;

import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.building.BuildingRepository;
import com.southpawn.bari360.payment.PaymentRepository;
import com.southpawn.bari360.payment.PaymentState;
import com.southpawn.bari360.technician.JobRepository;
import com.southpawn.bari360.technician.JobStatus;
import com.southpawn.bari360.technician.TechnicianRepository;
import com.southpawn.bari360.technician.VerificationStatus;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

// its own database: the demo rows must not leak into other test classes
@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
@SpringBootTest(properties = {"bari360.demo.enabled=true", "bari360.demo.pin=135790",
        "spring.datasource.url=jdbc:h2:mem:demoseed;DB_CLOSE_DELAY=-1"})
class ProdDemoSeederOnTest {
    @Autowired org.springframework.test.web.servlet.MockMvc mvc;
    @Autowired ProdDemoSeeder seeder;
    @Autowired UserRepository users;
    @Autowired BuildingRepository buildings;
    @Autowired TechnicianRepository technicians;
    @Autowired JobRepository jobs;
    @Autowired PaymentRepository payments;

    @Test
    void seedsTheDemoWorldOnceAndOnlyWithFakeNumbers() throws Exception {
        var demoUsers = users.findAll().stream().filter(User::isDemo).toList();
        assertFalse(demoUsers.isEmpty());
        // every seeded phone is in the fake range 8801000000001..8801000000099
        demoUsers.forEach(u -> assertTrue(ProdDemoSeeder.isFakePhone(u.getPhone()), u.getPhone()));
        // no seeded user has an Applink address, so no SMS can ever be sent to them
        demoUsers.forEach(u -> assertNull(u.getSubscriberId()));
        // only the two jury logins have a PIN
        Set<String> withPin = demoUsers.stream().filter(u -> u.getPinHash() != null).map(User::getPhone).collect(Collectors.toSet());
        assertEquals(Set.of("8801000000001", "8801000000002"), withPin);

        assertEquals(3, buildings.findAll().stream().filter(b -> b.isDemo()).count());
        var seeded = demoUsers.stream().filter(u -> ProdDemoSeeder.PHONES.contains(u.getPhone())).map(User::getId).collect(Collectors.toSet());
            var techs = technicians.findAll().stream().filter(t -> seeded.contains(t.getUserId())).toList();
        assertEquals(10, techs.size());
        assertEquals(8, techs.stream().filter(t -> t.getVerificationStatus() == VerificationStatus.VERIFIED).count());
        Set<JobStatus> states = jobs.findAll().stream().filter(j -> j.isDemo()).map(j -> j.getStatus()).collect(Collectors.toSet());
        assertEquals(Set.of(JobStatus.values()), states);
        Set<PaymentState> pay = payments.findAll().stream().filter(p -> p.isDemo()).map(p -> p.getState()).collect(Collectors.toSet());
        assertTrue(pay.containsAll(Set.of(PaymentState.PAID_HELD, PaymentState.DISPUTED, PaymentState.RELEASED)));

        // running it again changes nothing
        long usersBefore = users.count(), jobsBefore = jobs.count(), paymentsBefore = payments.count();
        seeder.run(null);
        assertEquals(usersBefore, users.count());
        assertEquals(jobsBefore, jobs.count());
        assertEquals(paymentsBefore, payments.count());
    }

    @Test
    void theLoginPageShowsTheDemoBoxAndDemoPagesShowTheBadge() throws Exception {
        String login = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/login"))
                .andReturn().getResponse().getContentAsString();
        assertTrue(login.contains("Try the demo") && login.contains("8801000000001") && login.contains("8801000000002"));
        assertFalse(login.contains("135790")); // the PIN is never printed

        var landlord = users.findByPhone("8801000000001").orElseThrow();
        var session = new org.springframework.mock.web.MockHttpSession();
        session.setAttribute(com.southpawn.bari360.auth.SessionUser.KEY,
                new com.southpawn.bari360.auth.SessionUser(landlord.getId(), landlord.getPhone(), landlord.getRole()));
        var b = buildings.findByOwnerId(landlord.getId()).get(0);
        String page = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/building/" + b.getId()).session(session))
                .andReturn().getResponse().getContentAsString();
        assertTrue(page.contains("Demo House, Mirpur") && page.contains(">Demo<"), "building page should carry the Demo badge");
    }
}
