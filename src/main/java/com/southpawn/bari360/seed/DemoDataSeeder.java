package com.southpawn.bari360.seed;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.building.*;
import com.southpawn.bari360.technician.*;
import com.southpawn.bari360.tenancy.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Dev-only demo data. Each block runs only when its table is empty. Test data only. */
@Component
@Profile("dev")
public class DemoDataSeeder implements ApplicationRunner {
    private record DemoTech(String name, String phone, String trade, String area, double rating) {}

    private static final List<DemoTech> TECHNICIANS = List.of(
            new DemoTech("Demo Rahim", "8801000000101", "Plumber", "Mirpur", 4.6),
            new DemoTech("Demo Karim", "8801000000102", "Electrician", "Dhanmondi", 4.8),
            new DemoTech("Demo Salma", "8801000000103", "AC", "Uttara", 4.4),
            new DemoTech("Demo Jamal", "8801000000104", "Lift", "Gulshan", 4.2),
            new DemoTech("Demo Nasir", "8801000000105", "CCTV", "Mirpur", 4.5),
            new DemoTech("Demo Tania", "8801000000106", "Solar", "Banani", 4.7));

    private final TechnicianRepository technicians;
    private final UserRepository users;
    private final BuildingRepository buildings;
    private final FlatRepository flats;
    private final TenancyRepository tenancies;
    private final BariCodeService codes;
    private final String landlordPhone;
    private final String tenantPhone;

    public DemoDataSeeder(TechnicianRepository technicians, UserRepository users, BuildingRepository buildings,
                          FlatRepository flats, TenancyRepository tenancies, BariCodeService codes,
                          @Value("${DEMO_LANDLORD_PHONE:8801000000010}") String landlordPhone,
                          @Value("${DEMO_TENANT_PHONE:8801000000011}") String tenantPhone) {
        this.technicians = technicians;
        this.users = users;
        this.buildings = buildings;
        this.flats = flats;
        this.tenancies = tenancies;
        this.codes = codes;
        this.landlordPhone = orDefault(landlordPhone, "8801000000010");
        this.tenantPhone = orDefault(tenantPhone, "8801000000011");
    }

    private static String orDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (buildings.count() == 0) seedBuilding();
        if (technicians.count() == 0) seedTechnicians();
    }

    private void seedBuilding() {
        User landlord = user(landlordPhone, "Demo Landlord", Role.LANDLORD);
        User tenant = user(tenantPhone, "Demo Tenant", Role.TENANT);

        Building b = new Building();
        b.setOwnerId(landlord.getId());
        b.setName("Demo House, Mirpur");
        b.setLat(23.8223);
        b.setLng(90.3654);
        b.setAddressNote("Mirpur, Dhaka (demo)");
        b.setBariCode(codes.generate());
        buildings.save(b);

        Flat first = flat(b, "3A", "15000");
        flat(b, "3B", "18000");
        flat(b, "4A", "22000");

        Tenancy t = new Tenancy();
        t.setFlatId(first.getId());
        t.setTenantId(tenant.getId());
        t.setStatus(TenancyStatus.APPROVED);
        t.setApprovedAt(Instant.now());
        tenancies.save(t);
    }

    private void seedTechnicians() {
        for (DemoTech d : TECHNICIANS) {
            User u = user(d.phone(), d.name(), Role.TECHNICIAN);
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

    private User user(String phone, String name, Role role) {
        return users.findByPhone(phone).orElseGet(() -> {
            User u = new User();
            u.setPhone(phone);
            u.setName(name);
            u.setRole(role);
            u.setVerified(true);
            return users.save(u);
        });
    }

    private Flat flat(Building b, String label, String rent) {
        Flat f = new Flat();
        f.setBuildingId(b.getId());
        f.setLabel(label);
        f.setMonthlyRent(new BigDecimal(rent));
        return flats.save(f);
    }
}
