package com.southpawn.bari360.seed;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.config.StaffRoles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admins and inspectors are provisioned by the operator, never by self sign-up (a PIN does not prove a phone is yours).
 * For each phone in BARI360_ADMIN_PHONES / ADMIN_PHONE / BARI360_INSPECTOR_PHONES an account with that role is created
 * with the initial PIN from BARI360_STAFF_PIN, or has the PIN set if it has none. With no PIN configured nothing is
 * created. An existing account of another role is left alone (it may belong to someone else).
 */
@Component
@org.springframework.core.annotation.Order(10)
public class StaffProvisioner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(StaffProvisioner.class);
    private final UserRepository users;
    private final StaffRoles staff;
    private final PasswordEncoder encoder;
    private final String initialPin;

    public StaffProvisioner(UserRepository users, StaffRoles staff, PasswordEncoder encoder,
                            @Value("${bari360.staff.initial-pin:}") String initialPin) {
        this.users = users;
        this.staff = staff;
        this.encoder = encoder;
        this.initialPin = initialPin == null ? "" : initialPin.trim();
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (staff.admins().isEmpty() && staff.inspectors().isEmpty()) return;
        if (!initialPin.matches("\\d{6}")) {
            log.warn("Staff phones are configured but BARI360_STAFF_PIN is not a 6-digit PIN: no staff account was set up");
            return;
        }
        staff.admins().forEach(p -> provision(p, Role.ADMIN, "Bari360 Admin"));
        staff.inspectors().stream().filter(p -> !staff.admins().contains(p))
                .forEach(p -> provision(p, Role.INSPECTOR, "Bari360 Inspector"));
    }

    private void provision(String phone, Role role, String name) {
        var existing = users.findByPhone(phone);
        if (existing.isPresent()) {
            User u = existing.get();
            if (u.getRole() == role && u.getPinHash() == null) {
                u.setPinHash(encoder.encode(initialPin));
                users.save(u);
                log.info("Set the initial PIN for a {} account", role);
            } else if (u.getRole() != role) {
                log.warn("A {} phone already has a {} account; left unchanged", role, u.getRole());
            }
            return;
        }
        User u = new User();
        u.setPhone(phone);
        u.setName(name);
        u.setRole(role);
        u.setVerified(true);
        u.setPinHash(encoder.encode(initialPin));
        users.save(u);
        log.info("Created a {} account", role);
    }
}
