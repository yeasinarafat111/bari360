package com.southpawn.bari360.seed;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Seeds one ADMIN user from env ADMIN_PHONE in all profiles, only if missing. */
@Component
public class AdminSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final UserRepository users;
    private final String adminPhone;

    public AdminSeeder(UserRepository users, @Value("${ADMIN_PHONE:}") String adminPhone) {
        this.users = users;
        this.adminPhone = normalizePhone(adminPhone);
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (adminPhone == null) return;
        if (users.findByPhone(adminPhone).isPresent()) return;
        User admin = new User();
        admin.setPhone(adminPhone);
        admin.setName("Bari360 Admin");
        admin.setRole(Role.ADMIN);
        admin.setVerified(true);
        users.save(admin);
        log.info("Seeded ADMIN user from ADMIN_PHONE");
    }

    static String normalizePhone(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String digits = raw.replaceAll("\\D", "");
        if (digits.matches("01\\d{9}")) digits = "88" + digits;
        return digits.matches("8801\\d{9}") ? digits : null;
    }
}
