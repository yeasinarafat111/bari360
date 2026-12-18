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

/** BARI360_DEMO_DATA unset: the seeder does not even exist, so nothing is created. */
@SpringBootTest
class ProdDemoSeederOffTest {
    @Autowired ApplicationContext ctx;
    @Autowired UserRepository users;

    @Test
    void offByDefault() {
        assertEquals(0, ctx.getBeanNamesForType(ProdDemoSeeder.class).length);
        assertTrue(users.findAll().stream().noneMatch(User::isDemo));
    }

    @Test
    void fakeRangeCheck() {
        assertTrue(ProdDemoSeeder.isFakePhone("8801000000001"));
        assertTrue(ProdDemoSeeder.isFakePhone("8801000000099"));
        assertFalse(ProdDemoSeeder.isFakePhone("8801000000100"));
        assertFalse(ProdDemoSeeder.isFakePhone("8801000000000"));
        assertFalse(ProdDemoSeeder.isFakePhone("8801712345678"));
        assertFalse(ProdDemoSeeder.isFakePhone("01000000001"));
        assertFalse(ProdDemoSeeder.isFakePhone(null));
    }
}
