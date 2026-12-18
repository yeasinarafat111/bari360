package com.southpawn.bari360.seed;

import com.southpawn.bari360.applink.Subscription;
import com.southpawn.bari360.applink.SubscriptionRepository;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.building.BariCodeService;
import com.southpawn.bari360.building.Building;
import com.southpawn.bari360.building.BuildingRepository;
import com.southpawn.bari360.building.Flat;
import com.southpawn.bari360.building.FlatRepository;
import com.southpawn.bari360.payment.*;
import com.southpawn.bari360.rent.RentRecord;
import com.southpawn.bari360.rent.RentRecordRepository;
import com.southpawn.bari360.technician.*;
import com.southpawn.bari360.tenancy.Tenancy;
import com.southpawn.bari360.tenancy.TenancyRepository;
import com.southpawn.bari360.tenancy.TenancyStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Live demo data for the jury, opt-in: it runs in ANY profile, but only when BARI360_DEMO_DATA=true. It never runs
 * otherwise. Idempotent: if the marker (the demo landlord, flagged demo) exists it does nothing.
 *
 * <ul>
 *   <li>Phones are fake and inside {@link #FIRST_PHONE}..{@link #LAST_PHONE}: never real, never subscribed, so no SMS
 *       can reach them (SMS needs a subscribed mirror row, and none of them has a subscriberId).</li>
 *   <li>Only the demo landlord and demo technician have a PIN (BARI360_DEMO_PIN, no default). Every other demo
 *       account cannot sign in.</li>
 *   <li>Every row it creates has demo=true and shows a small "Demo" badge.</li>
 * </ul>
 */
@Component
@org.springframework.core.annotation.Order(2)
@ConditionalOnProperty(name = "bari360.demo.enabled", havingValue = "true")
public class ProdDemoSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ProdDemoSeeder.class);
    public static final long FIRST_PHONE = 8801000000001L;
    public static final long LAST_PHONE = 8801000000099L;
    public static final String DEMO_LANDLORD = "8801000000001";
    public static final String DEMO_TECHNICIAN = "8801000000002";
    private static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");

    /** Every number this seeder creates. */
    static final List<String> PHONES = List.of(DEMO_LANDLORD, DEMO_TECHNICIAN, "8801000000003", "8801000000004",
            "8801000000040", "8801000000051", "8801000000052", "8801000000053", "8801000000054", "8801000000055",
            "8801000000056", "8801000000021", "8801000000022", "8801000000023", "8801000000024", "8801000000025",
            "8801000000026", "8801000000027", "8801000000028", "8801000000029");

    private record TechSpec(String phone, String name, String trade, String area, double rating, int jobs,
                            VerificationStatus status) {}

    private static final List<TechSpec> TECHS = List.of(
            new TechSpec(DEMO_TECHNICIAN, "Demo Technician", "AC", "Mirpur", 4.9, 14, VerificationStatus.VERIFIED),
            new TechSpec("8801000000021", "Demo Rahim", "Plumber", "Mirpur", 4.6, 8, VerificationStatus.VERIFIED),
            new TechSpec("8801000000022", "Demo Karim", "Electrician", "Dhanmondi", 4.8, 12, VerificationStatus.VERIFIED),
            new TechSpec("8801000000023", "Demo Salma", "AC", "Uttara", 4.8, 6, VerificationStatus.VERIFIED),
            new TechSpec("8801000000024", "Demo Jamal", "Lift", "Gulshan", 4.2, 4, VerificationStatus.VERIFIED),
            new TechSpec("8801000000025", "Demo Nasir", "CCTV", "Mirpur", 4.5, 3, VerificationStatus.VERIFIED),
            new TechSpec("8801000000026", "Demo Tania", "Solar", "Banani", 4.7, 7, VerificationStatus.VERIFIED),
            new TechSpec("8801000000027", "Demo Mizan", "Plumber", "Uttara", 4.4, 5, VerificationStatus.VERIFIED),
            new TechSpec("8801000000028", "Demo Farhana", "Electrician", "Dhanmondi", 0, 0, VerificationStatus.DOCS_CHECKED),
            new TechSpec("8801000000029", "Demo Sohel", "AC", "Uttara", 0, 0, VerificationStatus.APPLIED));

    private final UserRepository users;
    private final BuildingRepository buildings;
    private final FlatRepository flats;
    private final TenancyRepository tenancies;
    private final RentRecordRepository rents;
    private final TechnicianRepository technicians;
    private final SkillTestRecordRepository skillTests;
    private final TrainingRecordRepository trainings;
    private final JobRepository jobs;
    private final ExtraWorkRequestRepository extras;
    private final EvidenceFileRepository evidence;
    private final EvidenceStorage storage;
    private final PaymentRepository payments;
    private final PaymentLedger ledger;
    private final DisputeRepository disputes;
    private final InspectionCheckRepository checks;
    private final SubscriptionRepository subscriptions;
    private final BariCodeService codes;
    private final PasswordEncoder encoder;
    private final Clock clock;
    private final String demoPin;

    public ProdDemoSeeder(UserRepository users, BuildingRepository buildings, FlatRepository flats,
                          TenancyRepository tenancies, RentRecordRepository rents, TechnicianRepository technicians,
                          SkillTestRecordRepository skillTests, TrainingRecordRepository trainings, JobRepository jobs,
                          ExtraWorkRequestRepository extras, EvidenceFileRepository evidence, EvidenceStorage storage,
                          PaymentRepository payments, PaymentLedger ledger, DisputeRepository disputes,
                          InspectionCheckRepository checks, SubscriptionRepository subscriptions,
                          BariCodeService codes, PasswordEncoder encoder, Clock clock,
                          @Value("${bari360.demo.pin:}") String demoPin) {
        this.users = users;
        this.buildings = buildings;
        this.flats = flats;
        this.tenancies = tenancies;
        this.rents = rents;
        this.technicians = technicians;
        this.skillTests = skillTests;
        this.trainings = trainings;
        this.jobs = jobs;
        this.extras = extras;
        this.evidence = evidence;
        this.storage = storage;
        this.payments = payments;
        this.ledger = ledger;
        this.disputes = disputes;
        this.checks = checks;
        this.subscriptions = subscriptions;
        this.codes = codes;
        this.encoder = encoder;
        this.clock = clock;
        this.demoPin = demoPin == null ? "" : demoPin.trim();
    }

    /** True for a number the seeder may use. */
    public static boolean isFakePhone(String phone) {
        if (phone == null || !phone.matches("\\d{13}")) return false;
        long n = Long.parseLong(phone);
        return n >= FIRST_PHONE && n <= LAST_PHONE;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.findByPhone(DEMO_LANDLORD).filter(User::isDemo).isPresent()) {
            log.info("Demo data already present: nothing to do");
            return;
        }
        for (String phone : PHONES) { // never take over a number a real account already uses
            if (users.findByPhone(phone).filter(u -> !u.isDemo()).isPresent()) {
                log.warn("A non-demo account already uses one of the demo numbers: demo data was NOT seeded");
                return;
            }
        }
        if (!demoPin.matches("\\d{6}")) {
            log.warn("BARI360_DEMO_DATA=true but BARI360_DEMO_PIN is not a 6-digit PIN: demo data was NOT seeded");
            return;
        }
        Instant now = clock.instant();
        String photo = storePlaceholderPhoto();

        User landlord = user(DEMO_LANDLORD, "Demo Landlord", Role.LANDLORD, true);
        User landlord2 = user("8801000000003", "Demo Landlord Dhanmondi", Role.LANDLORD, false);
        User landlord3 = user("8801000000004", "Demo Landlord Uttara", Role.LANDLORD, false);
        User inspector = user("8801000000040", "Demo Inspector", Role.INSPECTOR, false);
        // The demo landlord needs an active plan to see landlord pages. No subscriberId: no SMS can ever be sent.
        var plan = new Subscription();
        plan.setLandlordId(landlord.getId());
        plan.setStatus("REGISTERED");
        plan.setStatusUpdatedAt(now);
        plan.setLastConfirmedAt(now);
        plan.setDemo(true);
        subscriptions.save(plan);

        Building mirpur = building(landlord, "Demo House, Mirpur", 23.8223, 90.3654, "Mirpur, Dhaka (demo)");
        Building dhanmondi = building(landlord2, "Demo Villa, Dhanmondi", 23.7465, 90.3760, "Dhanmondi, Dhaka (demo)");
        Building uttara = building(landlord3, "Demo Tower, Uttara", 23.8759, 90.3795, "Uttara, Dhaka (demo)");
        Flat m3a = flat(mirpur, "3A", "15000"), m3b = flat(mirpur, "3B", "18000"), m4a = flat(mirpur, "4A", "22000");
        flat(mirpur, "4B", "20000");
        Flat d1a = flat(dhanmondi, "1A", "30000"), d2a = flat(dhanmondi, "2A", "32000");
        flat(dhanmondi, "3A", "35000");
        Flat u5a = flat(uttara, "5A", "17000");
        flat(uttara, "5B", "17500");
        flat(uttara, "6A", "19000");

        User t1 = user("8801000000051", "Demo Tenant Anika", Role.TENANT, false);
        User t2 = user("8801000000052", "Demo Tenant Babul", Role.TENANT, false);
        User t3 = user("8801000000053", "Demo Tenant Chandni", Role.TENANT, false);
        User t4 = user("8801000000054", "Demo Tenant Dipu", Role.TENANT, false);
        User t5 = user("8801000000055", "Demo Tenant Eva", Role.TENANT, false);
        User t6 = user("8801000000056", "Demo Tenant Faisal", Role.TENANT, false);
        Tenancy tn1 = tenancy(m3a, t1, TenancyStatus.APPROVED);
        Tenancy tn2 = tenancy(m3b, t2, TenancyStatus.APPROVED);
        Tenancy tn3 = tenancy(m4a, t3, TenancyStatus.APPROVED);
        Tenancy tn4 = tenancy(d1a, t4, TenancyStatus.APPROVED);
        tenancy(d2a, t5, TenancyStatus.REQUESTED);
        tenancy(u5a, t6, TenancyStatus.REQUESTED);
        rentHistory(tn1, m3a, 2); // paid for the older two months, this month due
        rentHistory(tn2, m3b, 3); // everything paid
        rentHistory(tn3, m4a, 1); // two months overdue
        rentHistory(tn4, d1a, 2);

        Technician demoTech = null;
        Technician acOther = null;
        for (TechSpec s : TECHS) {
            Technician t = technician(s);
            if (DEMO_TECHNICIAN.equals(s.phone())) demoTech = t;
            if ("8801000000023".equals(s.phone())) acOther = t;
        }
        seedJobs(landlord, t1, mirpur, m3a, demoTech, acOther, inspector, photo, now);
        log.info("Demo data seeded (fake numbers only)");
    }

    // ---------------------------------------------------------------- jobs, payments, disputes

    private void seedJobs(User landlord, User tenant, Building b, Flat f, Technician tech, Technician otherAc,
                          User inspector, String photo, Instant now) {
        Actor system = new Actor(null, "DEMO");
        // 1 REQUESTED: a tenant repair waiting for the landlord to say who pays
        Job requested = job(tenant, tech, JobStatus.REQUESTED, "Bedroom AC cooling low", null, null, now.minus(2, ChronoUnit.HOURS));
        requested.setBuildingId(b.getId());
        requested.setFlatId(f.getId());
        requested.setLandlordId(landlord.getId());
        requested.setLandlordApproval(LandlordApproval.PENDING);
        jobs.save(requested);
        // 2 QUOTED
        job(landlord, tech, JobStatus.QUOTED, "Living room AC servicing", "Split AC basic servicing & wash",
                BigDecimal.valueOf(800), now.minus(5, ChronoUnit.HOURS));
        // 3 ACCEPTED: waiting for the customer's payment
        Job accepted = job(landlord, tech, JobStatus.ACCEPTED, "Master bedroom AC jet wash", "AC master servicing (jet wash)",
                BigDecimal.valueOf(1500), now.minus(1, ChronoUnit.DAYS));
        accepted.setStartCode("2468");
        jobs.save(accepted);
        payment(accepted, landlord, tech, BigDecimal.valueOf(1500), PaymentState.AWAITING_PAYMENT, system);
        // 4 STARTED, paid and held, with an AC gas-refill extra-work request and gauge evidence
        Job started = job(landlord, tech, JobStatus.STARTED, "Guest room AC not cooling", "AC gas refill (with gauge check)",
                BigDecimal.valueOf(2500), now.minus(3, ChronoUnit.HOURS));
        started.setStartCode("1357");
        started.setFinishCode("9753");
        jobs.save(started);
        payment(started, landlord, tech, BigDecimal.valueOf(2500), PaymentState.PAID_HELD, system);
        evidenceFor(started, tech, EvidenceKind.BEFORE, photo, null);
        var extra = new ExtraWorkRequest();
        extra.setJobId(started.getId());
        extra.setReason("AC gas refill");
        extra.setPrice(BigDecimal.valueOf(1800));
        extra.setAcGasRefill(true);
        extra.setRoomTemperature(BigDecimal.valueOf(31));
        extra.setStatus(ExtraWorkStatus.PENDING);
        extra.setDemo(true);
        extra = extras.save(extra);
        EvidenceFile gauge = evidenceFor(started, tech, EvidenceKind.AC_GAUGE, photo, extra.getId());
        extra.setGaugePhotoId(gauge.getId());
        extras.save(extra);
        // 5 COMPLETED
        Job completed = job(landlord, tech, JobStatus.COMPLETED, "Dining AC filter and coil wash", "Split AC basic servicing & wash",
                BigDecimal.valueOf(800), now.minus(1, ChronoUnit.DAYS));
        completed.setCompletedAt(now.minus(1, ChronoUnit.HOURS));
        jobs.save(completed);
        // 6 CLOSED yesterday, PAID_HELD for 3 days
        Job closedHeld = closed(landlord, tech, "Office AC installation", "AC installation / uninstallation",
                BigDecimal.valueOf(2000), 5, "Neat installation and clear gauge check.", now.minus(1, ChronoUnit.DAYS), photo);
        Payment held = payment(closedHeld, landlord, tech, BigDecimal.valueOf(2000), PaymentState.PAID_HELD, system);
        held.setHoldUntil(closedHeld.getClosedAt().plus(PaymentService.HOLD));
        payments.save(held);
        // 7 CLOSED, dispute opened, inspector assigned: the payment is DISPUTED
        Job disputedJob = closed(landlord, tech, "Kitchen AC gas top-up", "AC gas refill (with gauge check)",
                BigDecimal.valueOf(2500), 2, "Cooling is still weak.", now.minus(2, ChronoUnit.DAYS), photo);
        Payment disputed = payment(disputedJob, landlord, tech, BigDecimal.valueOf(2500), PaymentState.DISPUTED, system);
        disputed.setHoldUntil(disputedJob.getClosedAt().plus(PaymentService.HOLD));
        payments.save(disputed);
        Dispute open = dispute(disputed, disputedJob, landlord, "The room is still warm after the gas refill.", inspector, now);
        for (var item : ChecklistCatalog.forTrade("AC")) { // the inspector is part way through the checklist
            var c = new InspectionCheck();
            c.setDisputeId(open.getId());
            c.setItemKey(item.key());
            c.setLabel(item.label());
            c.setPassed(!item.key().toLowerCase().contains("leak"));
            c.setReading(item.key().toLowerCase().contains("gauge") ? "62 psi at 29 C" : null);
            c.setDemo(true);
            checks.save(c);
        }
        // 8 CLOSED 6 days ago: a dispute was decided for the technician, the payment is RELEASED
        Job releasedJob = closed(landlord, tech, "Bedroom AC cleaning", "Split AC basic servicing & wash",
                BigDecimal.valueOf(1200), 4, "Fine in the end.", now.minus(6, ChronoUnit.DAYS), photo);
        Payment released = payment(releasedJob, landlord, tech, BigDecimal.valueOf(1200), PaymentState.RELEASED, system);
        Dispute decided = dispute(released, releasedJob, landlord, "Water dripped after the wash.", inspector, now.minus(5, ChronoUnit.DAYS));
        decided.setStatus(DisputeStatus.RESOLVED);
        decided.setVerdict(Verdict.TECHNICIAN_RIGHT);
        decided.setVerdictNote("Drain pipe was already loose before the visit; the work followed the manufacturer guideline.");
        decided.setResolvedAt(now.minus(4, ChronoUnit.DAYS));
        disputes.save(decided);
        // 9 CANCELLED
        job(landlord, otherAc, JobStatus.CANCELLED, "Balcony AC relocation", null, null, now.minus(3, ChronoUnit.DAYS));
    }

    private Job closed(User requester, Technician tech, String desc, String item, BigDecimal price, int rating,
                       String comment, Instant closedAt, String photo) {
        Job j = job(requester, tech, JobStatus.CLOSED, desc, item, price, closedAt.minus(2, ChronoUnit.DAYS));
        j.setRating(rating);
        j.setRatingComment(comment);
        j.setCompletedAt(closedAt.minus(3, ChronoUnit.HOURS));
        j.setClosedAt(closedAt);
        jobs.save(j);
        evidenceFor(j, tech, EvidenceKind.BEFORE, photo, null);
        evidenceFor(j, tech, EvidenceKind.AFTER, photo, null);
        return j;
    }

    private Job job(User requester, Technician tech, JobStatus status, String desc, String item, BigDecimal price, Instant createdAt) {
        Job j = new Job();
        j.setRequesterId(requester.getId());
        j.setTechnicianId(tech.getId());
        j.setStatus(status);
        j.setDescription(desc);
        j.setRateCardItem(item);
        j.setPrice(price);
        j.setCreatedAt(createdAt);
        j.setDemo(true);
        return jobs.save(j);
    }

    /** Opens a payment and walks it to the target state through the ledger, so the audit trail is real. */
    private Payment payment(Job job, User payer, Technician tech, BigDecimal amount, PaymentState target, Actor actor) {
        var p = new Payment();
        p.setJobId(job.getId());
        p.setKind(PaymentKind.JOB);
        p.setAmount(amount);
        p.setPayerId(payer.getId());
        p.setTechnicianId(tech.getId());
        p.setDemo(true);
        p = ledger.open(p, actor, "Demo data");
        if (target == PaymentState.AWAITING_PAYMENT) return p;
        p.setMethod(PayoutMethod.BKASH);
        p.setCustomerReference("DEMO" + job.getId());
        p.setPaidAt(clock.instant().minus(1, ChronoUnit.DAYS));
        p = ledger.move(p, PaymentState.PAID_HELD, actor, "Demo data");
        if (target == PaymentState.PAID_HELD) return p;
        if (target == PaymentState.DISPUTED) return ledger.move(p, PaymentState.DISPUTED, actor, "Demo data");
        p = ledger.move(p, PaymentState.RELEASE_DUE, actor, "Demo data");
        p.setReleaseDueAt(clock.instant().minus(4, ChronoUnit.DAYS));
        p.setPayoutReference("DEMO-PAYOUT");
        p.setReleasedAt(clock.instant().minus(3, ChronoUnit.DAYS));
        p.setCommissionAmount(amount.multiply(new BigDecimal("0.10")));
        p.setNetAmount(amount.subtract(p.getCommissionAmount()));
        return ledger.move(p, PaymentState.RELEASED, actor, "Demo data");
    }

    private Dispute dispute(Payment p, Job job, User opener, String reason, User inspector, Instant at) {
        var d = new Dispute();
        d.setPaymentId(p.getId());
        d.setJobId(job.getId());
        d.setOpenedBy(opener.getId());
        d.setReason(reason);
        d.setStatus(DisputeStatus.ASSIGNED);
        d.setInspectorId(inspector.getId());
        d.setOpenedAt(at.minus(1, ChronoUnit.DAYS));
        d.setAssignedAt(at);
        d.setDemo(true);
        return disputes.save(d);
    }

    private EvidenceFile evidenceFor(Job job, Technician tech, EvidenceKind kind, String key, Long extraId) {
        var e = new EvidenceFile();
        e.setStorageKey(storage.store(new BytesFile(photoBytes)).storageKey()); // storage keys are unique: one stored copy per row
        e.setContentType("image/png");
        e.setOwnerUserId(tech.getUserId());
        e.setTechnicianId(tech.getId());
        e.setJobId(job.getId());
        e.setExtraWorkId(extraId);
        e.setKind(kind);
        e.setDemo(true);
        return evidence.save(e);
    }

    // ---------------------------------------------------------------- people, buildings, rent

    private User user(String phone, String name, Role role, boolean canSignIn) {
        if (!isFakePhone(phone)) throw new IllegalStateException("Demo phone outside the fake range");
        var u = new User();
        u.setPhone(phone);
        u.setName(name);
        u.setRole(role);
        u.setVerified(true);
        u.setDemo(true);
        if (canSignIn) u.setPinHash(encoder.encode(demoPin)); // only the two jury logins can sign in
        return users.save(u);
    }

    private Building building(User owner, String name, double lat, double lng, String note) {
        var b = new Building();
        b.setOwnerId(owner.getId());
        b.setName(name);
        b.setLat(lat);
        b.setLng(lng);
        b.setAddressNote(note);
        b.setBariCode(codes.generate());
        b.setDemo(true);
        return buildings.save(b);
    }

    private Flat flat(Building b, String label, String rent) {
        var f = new Flat();
        f.setBuildingId(b.getId());
        f.setLabel(label);
        f.setMonthlyRent(new BigDecimal(rent));
        f.setDemo(true);
        return flats.save(f);
    }

    private Tenancy tenancy(Flat f, User tenant, TenancyStatus status) {
        var t = new Tenancy();
        t.setFlatId(f.getId());
        t.setTenantId(tenant.getId());
        t.setStatus(status);
        if (status == TenancyStatus.APPROVED) t.setApprovedAt(clock.instant());
        t.setDemo(true);
        return tenancies.save(t);
    }

    /** Last 3 months. paidMonths = how many of the older months are paid (the newest is paid only when all 3 are). */
    private void rentHistory(Tenancy t, Flat f, int paidMonths) {
        YearMonth now = YearMonth.now(clock.withZone(DHAKA));
        for (int back = 2; back >= 0; back--) {
            YearMonth m = now.minusMonths(back);
            var r = new RentRecord();
            r.setTenancyId(t.getId());
            r.setMonth(m.toString());
            r.setAmount(f.getMonthlyRent());
            int age = 2 - back; // 0 = oldest
            if (age < paidMonths) r.setPaidOn(LocalDate.of(m.getYear(), m.getMonth(), 5));
            r.setDemo(true);
            rents.save(r);
        }
    }

    private Technician technician(TechSpec s) {
        User u = user(s.phone(), s.name(), s.status() == VerificationStatus.VERIFIED ? Role.TECHNICIAN : Role.TENANT,
                DEMO_TECHNICIAN.equals(s.phone()));
        var t = new Technician();
        t.setUserId(u.getId());
        t.setTrade(s.trade());
        t.setTrades(s.trade());
        t.setArea(s.area());
        t.setNidLast4("4321");
        t.setDemo(true);
        t.setVerificationStatus(s.status());
        if (s.status() == VerificationStatus.VERIFIED) {
            t.setRating(s.rating());
            t.setRatingCount(s.jobs());
            t.setCompletedJobs(s.jobs());
            t.setEvidenceCompleteJobs(s.jobs());
            t.setVerifiedAt(clock.instant());
        }
        t.setTrustScore(TrustScoreCalculator.calculate(t));
        t = technicians.save(t);
        if (s.status() == VerificationStatus.VERIFIED) {
            var st = new SkillTestRecord();
            st.setTechnicianId(t.getId());
            st.setTestDate(LocalDate.now(clock).minusDays(20));
            st.setInspectorName("Demo Inspector");
            st.setTrade(s.trade());
            st.setScore(88);
            st.setPassed(true);
            st.setNotes("Passed the practical test (demo).");
            st.setDemo(true);
            skillTests.save(st);
            if ("AC".equals(s.trade())) {
                var tr = new TrainingRecord();
                tr.setTechnicianId(t.getId());
                tr.setTrainingDate(LocalDate.now(clock).minusDays(10));
                tr.setTopic("AC Gas Refill Evidence & Customer Transparency");
                tr.setInspectorName("Demo Inspector");
                tr.setNotes("Completed gauge photo and room temperature checklist (demo).");
                tr.setDemo(true);
                trainings.save(tr);
            }
        }
        return t;
    }

    // ---------------------------------------------------------------- placeholder photo

    private byte[] photoBytes;

    /** Loads static/icons/icon-192.png, the placeholder evidence image (each evidence row stores its own copy). */
    private String storePlaceholderPhoto() {
        try (InputStream in = new ClassPathResource("static/icons/icon-192.png").getInputStream()) {
            photoBytes = in.readAllBytes();
            return "placeholder";
        } catch (IOException e) {
            throw new IllegalStateException("Could not read the placeholder image", e);
        }
    }

    private record BytesFile(byte[] bytes) implements MultipartFile {
        public String getName() { return "photo"; }
        public String getOriginalFilename() { return "demo.png"; }
        public String getContentType() { return "image/png"; }
        public boolean isEmpty() { return bytes.length == 0; }
        public long getSize() { return bytes.length; }
        public byte[] getBytes() { return bytes; }
        public InputStream getInputStream() { return new java.io.ByteArrayInputStream(bytes); }
        public void transferTo(java.io.File dest) throws IOException { java.nio.file.Files.write(dest.toPath(), bytes); }
    }
}
