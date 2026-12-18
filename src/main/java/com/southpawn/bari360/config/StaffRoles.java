package com.southpawn.bari360.config;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.PhoneNumbers;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Which phone numbers are Bari360 staff. Staff is decided by configuration only
 * (BARI360_ADMIN_PHONES, BARI360_INSPECTOR_PHONES, comma separated), never by what a user picks at sign-up.
 */
@Component
public class StaffRoles {

    private final Set<String> admins;
    private final Set<String> inspectors;

    public StaffRoles(@Value("${bari360.staff.admin-phones:}") String adminPhones,
                      @Value("${bari360.staff.inspector-phones:}") String inspectorPhones) {
        this.admins = parse(adminPhones);
        this.inspectors = parse(inspectorPhones);
    }

    public static StaffRoles none() {
        return new StaffRoles("", "");
    }

    public Set<String> admins() {
        return admins;
    }

    public Set<String> inspectors() {
        return inspectors;
    }

    /** The staff role for this phone, if it is on a list (admin wins). */
    public Optional<Role> roleFor(String phone) {
        if (admins.contains(phone)) return Optional.of(Role.ADMIN);
        if (inspectors.contains(phone)) return Optional.of(Role.INSPECTOR);
        return Optional.empty();
    }

    private static Set<String> parse(String list) {
        if (list == null) return Set.of();
        return Arrays.stream(list.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                .map(PhoneNumbers::normalize).filter(p -> p != null).collect(Collectors.toUnmodifiableSet());
    }
}
