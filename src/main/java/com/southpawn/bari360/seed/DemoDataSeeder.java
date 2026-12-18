package com.southpawn.bari360.seed;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.building.*;
import com.southpawn.bari360.technician.*;
import com.southpawn.bari360.tenancy.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Dev-only demo data. Each block runs only when its table is empty. Test data only. */
@Component
@org.springframework.core.annotation.Order(1)
@Profile("dev")
public class DemoDataSeeder implements ApplicationRunner {
    private record DemoTech(String name, String phone, String trade, String area, double rating, int completedJobs) {}

    private static final List<DemoTech> TECHNICIANS = List.of(
            new DemoTech("Demo Rahim", "8801000000101", "Plumber", "Mirpur", 4.6, 8),
            new DemoTech("Demo Karim", "8801000000102", "Electrician", "Dhanmondi", 4.8, 12),
            new DemoTech("Demo Salma", "8801000000103", "AC", "Uttara", 4.8, 6),
            new DemoTech("Demo Jamal", "8801000000104", "Lift", "Gulshan", 4.2, 4),
            new DemoTech("Demo Nasir", "8801000000105", "CCTV", "Mirpur", 4.5, 3),
            new DemoTech("Demo Tania", "8801000000106", "Solar", "Banani", 4.7, 7));

    private final TechnicianRepository technicians;
    private final JobRepository jobs;
    private final SkillTestRecordRepository skillTests;
    private final TrainingRecordRepository trainings;
    private final UserRepository users;
    private final BuildingRepository buildings;
    private final FlatRepository flats;
    private final TenancyRepository tenancies;
    private final BariCodeService codes;
    private final String landlordPhone;
    private final String tenantPhone;
    private final org.springframework.security.crypto.password.PasswordEncoder encoder;
    /** Dev only: every demo account signs in with this PIN (printed in the README). */
    static final String DEV_PIN = "123456";

    public DemoDataSeeder(TechnicianRepository technicians, JobRepository jobs,
                          SkillTestRecordRepository skillTests, TrainingRecordRepository trainings,
                          UserRepository users, BuildingRepository buildings,
                          FlatRepository flats, TenancyRepository tenancies, BariCodeService codes,
                          @Value("${DEMO_LANDLORD_PHONE:8801000000010}") String landlordPhone,
                          @Value("${DEMO_TENANT_PHONE:8801000000011}") String tenantPhone,
                          org.springframework.security.crypto.password.PasswordEncoder encoder) {
        this.encoder = encoder;
        this.technicians = technicians;
        this.jobs = jobs;
        this.skillTests = skillTests;
        this.trainings = trainings;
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
        if (jobs.count() == 0) seedAcJobs();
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
            t.setTrades(d.trade());
            t.setArea(d.area());
            t.setNidLast4("4321");
            t.setRating(d.rating());
            t.setRatingCount(d.completedJobs());
            t.setCompletedJobs(d.completedJobs());
            t.setEvidenceCompleteJobs(d.completedJobs());
            t.setTrustScore(TrustScoreCalculator.calculate(t));
            t.setVerificationStatus(VerificationStatus.VERIFIED);
            t.setVerifiedAt(Instant.now());
            t.setDemo(true);
            technicians.save(t);

            if ("AC".equalsIgnoreCase(d.trade())) {
                SkillTestRecord st = new SkillTestRecord();
                st.setTechnicianId(t.getId());
                st.setTestDate(LocalDate.now().minusDays(20));
                st.setInspectorName("Inspector Hasan");
                st.setTrade("AC");
                st.setScore(92);
                st.setPassed(true);
                st.setNotes("Verified manifold gauge reading and split AC jet wash.");
                skillTests.save(st);

                TrainingRecord tr = new TrainingRecord();
                tr.setTechnicianId(t.getId());
                tr.setTrainingDate(LocalDate.now().minusDays(10));
                tr.setTopic("AC Gas Refill Evidence & Customer Transparency");
                tr.setInspectorName("Inspector Hasan");
                tr.setNotes("Completed gauge photo and room temperature checklist.");
                trainings.save(tr);
            }
        }
    }

    /** Seeds jobs in every JobStatus state for the verified AC technician (Demo Salma). */
    private void seedAcJobs() {
        Technician acTech = technicians.findAll().stream()
                .filter(t -> t.offersTrade("AC") && t.getVerificationStatus() == VerificationStatus.VERIFIED)
                .findFirst().orElse(null);
        User landlord = users.findByPhone(landlordPhone).orElse(null);
        User tenant = users.findByPhone(tenantPhone).orElse(null);
        if (acTech == null || landlord == null || tenant == null) return;

        Building b = buildings.findAll().stream().findFirst().orElse(null);
        Flat f = b != null ? flats.findByBuildingId(b.getId()).stream().findFirst().orElse(null) : null;

        // 1. REQUESTED (tenant rental repair awaiting landlord)
        Job requested = demoJob(tenant.getId(), acTech.getId(), JobStatus.REQUESTED,
                "Bedroom AC cooling low (demo requested)", null, null, null);
        if (b != null && f != null) {
            requested.setBuildingId(b.getId());
            requested.setFlatId(f.getId());
            requested.setLandlordId(landlord.getId());
            requested.setLandlordApproval(LandlordApproval.PENDING);
        }
        jobs.save(requested);

        // 2. QUOTED
        jobs.save(demoJob(landlord.getId(), acTech.getId(), JobStatus.QUOTED,
                "Living room AC basic servicing (demo quoted)", "Split AC basic servicing & wash",
                BigDecimal.valueOf(800), null));

        // 3. ACCEPTED (with start code)
        Job accepted = demoJob(landlord.getId(), acTech.getId(), JobStatus.ACCEPTED,
                "Master bedroom AC jet wash (demo accepted)", "AC master servicing (jet wash)",
                BigDecimal.valueOf(1500), null);
        accepted.setStartCode("2468");
        jobs.save(accepted);

        // 4. STARTED (with finish code)
        Job started = demoJob(landlord.getId(), acTech.getId(), JobStatus.STARTED,
                "Guest room AC gas check (demo started)", "AC gas refill (with gauge check)",
                BigDecimal.valueOf(2500), null);
        started.setStartCode("1357");
        started.setFinishCode("9753");
        jobs.save(started);

        // 5. COMPLETED
        Job completed = demoJob(landlord.getId(), acTech.getId(), JobStatus.COMPLETED,
                "Dining AC filter & coil wash (demo completed)", "Split AC basic servicing & wash",
                BigDecimal.valueOf(800), null);
        completed.setCompletedAt(Instant.now().minusSeconds(3600));
        jobs.save(completed);

        // 6. CLOSED (with rating)
        Job closed = demoJob(landlord.getId(), acTech.getId(), JobStatus.CLOSED,
                "Office AC installation (demo closed)", "AC installation / uninstallation",
                BigDecimal.valueOf(2000), 5);
        closed.setRatingComment("Neat installation and clear gauge check.");
        closed.setCompletedAt(Instant.now().minusSeconds(86400));
        closed.setClosedAt(Instant.now().minusSeconds(82800));
        jobs.save(closed);

        // 7. CANCELLED
        jobs.save(demoJob(landlord.getId(), acTech.getId(), JobStatus.CANCELLED,
                "Balcony AC relocation (demo cancelled)", null, null, null));
    }

    private Job demoJob(Long requesterId, Long techId, JobStatus status, String desc,
                        String rateItem, BigDecimal price, Integer rating) {
        Job j = new Job();
        j.setRequesterId(requesterId);
        j.setTechnicianId(techId);
        j.setStatus(status);
        j.setDescription(desc);
        j.setRateCardItem(rateItem);
        j.setPrice(price);
        j.setRating(rating);
        return j;
    }

    private User user(String phone, String name, Role role) {
        return users.findByPhone(phone).orElseGet(() -> {
            User u = new User();
            u.setPhone(phone);
            u.setName(name);
            u.setRole(role);
            u.setVerified(true);
            u.setPinHash(encoder.encode(DEV_PIN));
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
