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

@SpringBootTest(properties = {"bari360.demo.enabled=true"}) // no PIN: it refuses to seed
class ProdDemoSeederNoPinTest {
    @Autowired UserRepository users;

    @Test
    void withoutADemoPinNothingIsSeeded() {
        assertTrue(users.findAll().stream().noneMatch(User::isDemo));
    }
}

