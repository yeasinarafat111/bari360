package com.southpawn.bari360.technician;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Seeds a few clearly-marked demo technicians when the table is empty. Test data only. */
@Component
public class DemoTechnicianSeeder implements ApplicationRunner {
    private record Demo(String name, String phone, String trade, String area, double rating) {}

    private static final Demo[] DEMOS = {
            new Demo("Demo Rahim", "8801000000101", "Plumber", "Mirpur", 4.6),
            new Demo("Demo Karim", "8801000000102", "Electrician", "Dhanmondi", 4.8),
            new Demo("Demo Salma", "8801000000103", "AC", "Uttara", 4.4),
            new Demo("Demo Jamal", "8801000000104", "Lift", "Gulshan", 4.2),
            new Demo("Demo Nasir", "8801000000105", "CCTV", "Mirpur", 4.5),
            new Demo("Demo Tania", "8801000000106", "Solar", "Banani", 4.7),
    };

    private final TechnicianRepository technicians;
    private final UserRepository users;

    public DemoTechnicianSeeder(TechnicianRepository technicians, UserRepository users) {
        this.technicians = technicians;
        this.users = users;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (technicians.count() > 0) return;
        for (Demo d : DEMOS) {
            User u = users.findByPhone(d.phone()).orElseGet(() -> {
                User n = new User();
                n.setPhone(d.phone());
                n.setName(d.name());
                n.setRole(Role.TECHNICIAN);
                n.setVerified(true);
                return users.save(n);
            });
            Technician t = new Technician();
            t.setUserId(u.getId());
            t.setTrade(d.trade());
            t.setArea(d.area());
            t.setRating(d.rating());
            t.setVerificationStatus(VerificationStatus.VERIFIED);
            t.setDemo(true);
            technicians.save(t);
        }
    }
}
