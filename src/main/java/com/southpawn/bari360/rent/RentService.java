package com.southpawn.bari360.rent;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.notify.Notifier;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.building.Building;
import com.southpawn.bari360.building.BuildingRepository;
import com.southpawn.bari360.building.Flat;
import com.southpawn.bari360.building.FlatRepository;
import com.southpawn.bari360.rent.RentViews.*;
import com.southpawn.bari360.tenancy.Tenancy;
import com.southpawn.bari360.tenancy.TenancyRepository;
import com.southpawn.bari360.tenancy.TenancyStatus;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Monthly rent records, marking them paid, and SMS reminders and receipts. A failed SMS never undoes the action. */
@Service
@Transactional
public class RentService {

    private static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy");

    private final RentRecordRepository records;
    private final TenancyRepository tenancies;
    private final FlatRepository flats;
    private final BuildingRepository buildings;
    private final UserRepository users;
    private final Notifier notifier;
    private final Clock clock;

    public RentService(RentRecordRepository records, TenancyRepository tenancies, FlatRepository flats,
                       BuildingRepository buildings, UserRepository users, Notifier notifier, Clock clock) {
        this.records = records;
        this.tenancies = tenancies;
        this.flats = flats;
        this.buildings = buildings;
        this.users = users;
        this.notifier = notifier;
        this.clock = clock;
    }

    public String currentMonth() {
        return YearMonth.now(clock.withZone(DHAKA)).toString();
    }

    /** Creates the record for an approved tenancy and month if it is not there yet (safe to call twice). */
    public Optional<RentRecord> createMonthlyRecords(Long tenancyId, String month) {
        return tenancies.findById(tenancyId)
                .filter(t -> t.getStatus() == TenancyStatus.APPROVED)
                .flatMap(t -> flats.findById(t.getFlatId()))
                .map(f -> records.findByTenancyIdAndMonth(tenancyId, month).orElseGet(() -> {
                    RentRecord r = new RentRecord();
                    r.setTenancyId(tenancyId);
                    r.setMonth(month);
                    r.setAmount(f.getMonthlyRent());
                    return records.save(r);
                }));
    }

    /** This month's rent for every approved tenant of the landlord; creates missing records first. */
    public LandlordRent thisMonth(Long landlordId) {
        String month = currentMonth();
        List<LandlordRentRow> rows = new ArrayList<>();
        for (Building b : buildings.findByOwnerId(landlordId)) {
            for (Flat f : flats.findByBuildingId(b.getId())) {
                for (Tenancy t : tenancies.findByFlatId(f.getId())) {
                    if (t.getStatus() != TenancyStatus.APPROVED) continue;
                    createMonthlyRecords(t.getId(), month).ifPresent(r -> rows.add(new LandlordRentRow(r.getId(),
                            t.getId(), tenantName(t.getTenantId()), f.getLabel(), b.getName(), r.getAmount(),
                            r.getPaidOn() != null, r.getPaidOn() == null ? null : DAY.format(r.getPaidOn()))));
                }
            }
        }
        rows.sort(Comparator.comparing(LandlordRentRow::paid).thenComparing(LandlordRentRow::flatLabel));
        BigDecimal collected = rows.stream().filter(LandlordRentRow::paid).map(LandlordRentRow::amount)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new LandlordRent(month, (int) rows.stream().filter(r -> !r.paid()).count(), collected, rows);
    }

    public PaidOutcome markPaid(Long landlordId, Long recordId) {
        Optional<RentRecord> found = records.findById(recordId);
        if (found.isEmpty() || !ownedBy(landlordId, found.get().getTenancyId())) return PaidOutcome.NOT_FOUND;
        RentRecord r = found.get();
        if (r.getPaidOn() != null) return PaidOutcome.ALREADY_PAID;
        r.setPaidOn(LocalDate.now(clock.withZone(DHAKA)));
        records.save(r);
        tenantPhone(r.getTenancyId()).ifPresent(phone ->
                notifier.notify(phone, MessageTemplates.rentReceipt(r.getAmount(), r.getMonth())));
        return PaidOutcome.PAID;
    }

    public ReminderOutcome remind(Long landlordId, Long tenancyId) {
        if (!ownedBy(landlordId, tenancyId)) return ReminderOutcome.NOT_FOUND;
        Optional<RentRecord> due = createMonthlyRecords(tenancyId, currentMonth()).filter(r -> r.getPaidOn() == null);
        if (due.isEmpty()) return ReminderOutcome.NOTHING_DUE;
        String text = MessageTemplates.rentReminder(due.get().getAmount(), due.get().getMonth());
        boolean sent = tenantPhone(tenancyId).map(phone -> notifier.notify(phone, text)).orElse(false);
        return sent ? ReminderOutcome.SENT : ReminderOutcome.SMS_FAILED;
    }

    /** This month's rent for the tenant's approved flat; creates the record if it is not there yet. */
    public Optional<TenantRentRow> currentFor(Long tenantId) {
        String month = currentMonth();
        return tenancies.findByTenantId(tenantId).stream()
                .filter(t -> t.getStatus() == TenancyStatus.APPROVED)
                .findFirst()
                .flatMap(t -> createMonthlyRecords(t.getId(), month))
                .map(r -> new TenantRentRow(r.getMonth(), r.getAmount(), r.getPaidOn() != null,
                        r.getPaidOn() == null ? null : DAY.format(r.getPaidOn())));
    }

    /** The tenant's own rent history, newest month first. */
    @Transactional(readOnly = true)
    public List<TenantRentRow> historyFor(Long tenantId) {
        return tenancies.findByTenantId(tenantId).stream()
                .filter(t -> t.getStatus() == TenancyStatus.APPROVED)
                .flatMap(t -> records.findByTenancyId(t.getId()).stream())
                .sorted(Comparator.comparing(RentRecord::getMonth).reversed())
                .map(r -> new TenantRentRow(r.getMonth(), r.getAmount(), r.getPaidOn() != null,
                        r.getPaidOn() == null ? null : DAY.format(r.getPaidOn())))
                .toList();
    }

    private boolean ownedBy(Long landlordId, Long tenancyId) {
        return tenancies.findById(tenancyId)
                .flatMap(t -> flats.findById(t.getFlatId()))
                .flatMap(f -> buildings.findById(f.getBuildingId()))
                .map(b -> b.getOwnerId().equals(landlordId)).orElse(false);
    }

    private Optional<String> tenantPhone(Long tenancyId) {
        return tenancies.findById(tenancyId).flatMap(t -> users.findById(t.getTenantId())).map(User::getPhone);
    }

    private String tenantName(Long tenantId) {
        return users.findById(tenantId).map(User::getName).filter(n -> n != null && !n.isBlank()).orElse("Tenant");
    }
}
