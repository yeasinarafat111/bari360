package com.southpawn.bari360.tenancy;

import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.building.Building;
import com.southpawn.bari360.building.BuildingRepository;
import com.southpawn.bari360.building.Flat;
import com.southpawn.bari360.building.FlatRepository;
import com.southpawn.bari360.tenancy.TenancyViews.*;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.BiConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class TenancyService {
    private static final Logger log = LoggerFactory.getLogger(TenancyService.class);
    private static final DateTimeFormatter DAY =
            DateTimeFormatter.ofPattern("d MMM yyyy").withZone(ZoneId.of("Asia/Dhaka"));
    private static final Set<TenancyStatus> ACTIVE = EnumSet.of(TenancyStatus.REQUESTED, TenancyStatus.APPROVED);

    private final BuildingRepository buildings;
    private final FlatRepository flats;
    private final TenancyRepository tenancies;
    private final UserRepository users;
    private final List<TenancyEventListener> listeners;

    public TenancyService(BuildingRepository buildings, FlatRepository flats, TenancyRepository tenancies,
                          UserRepository users, List<TenancyEventListener> listeners) {
        this.listeners = listeners;
        this.buildings = buildings;
        this.flats = flats;
        this.tenancies = tenancies;
        this.users = users;
    }

    /** Find buildings by Bari Code, landlord phone (01XXXXXXXXX or 8801XXXXXXXXX) or landlord email. */
    @Transactional(readOnly = true)
    public List<BuildingMatch> search(String query) {
        String q = query == null ? "" : query.trim();
        List<Building> found = new ArrayList<>();
        if (q.matches("\\d{8}")) {
            buildings.findByBariCode(q).ifPresent(found::add);
        } else if (q.contains("@")) {
            users.findByEmail(q).ifPresent(u -> found.addAll(buildings.findByOwnerId(u.getId())));
        } else {
            String phone = normalizePhone(q);
            if (phone != null) users.findByPhone(phone).ifPresent(u -> found.addAll(buildings.findByOwnerId(u.getId())));
        }
        return found.stream().map(this::toMatch).toList();
    }

    public RequestOutcome requestFlat(Long tenantId, Long flatId) {
        if (flatId == null || flats.findById(flatId).isEmpty()) return RequestOutcome.NO_SUCH_FLAT;
        if (tenancies.findByTenantId(tenantId).stream().anyMatch(t -> ACTIVE.contains(t.getStatus())))
            return RequestOutcome.ALREADY_HAS_TENANCY;
        if (isTaken(flatId)) return RequestOutcome.FLAT_TAKEN;
        Tenancy t = new Tenancy();
        t.setFlatId(flatId);
        t.setTenantId(tenantId);
        tenancies.save(t);
        publish(t, TenancyEventListener::onRequested);
        return RequestOutcome.SENT;
    }

    @Transactional(readOnly = true)
    public LandlordRequests requestsFor(Long landlordId) {
        List<Building> mine = buildings.findByOwnerId(landlordId);
        List<RequestRow> rows = new ArrayList<>();
        int flatCount = 0, tenants = 0, pending = 0;
        for (Building b : mine) {
            for (Flat f : flats.findByBuildingId(b.getId())) {
                flatCount++;
                for (Tenancy t : tenancies.findByFlatId(f.getId())) {
                    if (t.getStatus() == TenancyStatus.ENDED) continue;
                    if (t.getStatus() == TenancyStatus.APPROVED) tenants++;
                    if (t.getStatus() == TenancyStatus.REQUESTED) pending++;
                    User tenant = users.findById(t.getTenantId()).orElse(null);
                    rows.add(new RequestRow(t.getId(),
                            tenant != null && tenant.getName() != null ? tenant.getName() : "Tenant",
                            tenant != null ? tenant.getPhone() : "", b.getName(), f.getLabel(), f.getMonthlyRent(),
                            t.getStatus(), DAY.format(t.getRequestedAt())));
                }
            }
        }
        rows.sort(Comparator.comparing(RequestRow::pending).reversed().thenComparing(RequestRow::id, Comparator.reverseOrder()));
        return new LandlordRequests(flatCount, tenants, pending, rows);
    }

    public DecisionOutcome decide(Long landlordId, Long tenancyId, boolean approve) {
        Optional<Tenancy> found = tenancies.findById(tenancyId);
        if (found.isEmpty()) return DecisionOutcome.NOT_FOUND;
        Tenancy t = found.get();
        boolean mine = flats.findById(t.getFlatId())
                .flatMap(f -> buildings.findById(f.getBuildingId()))
                .map(b -> b.getOwnerId().equals(landlordId)).orElse(false);
        if (!mine) return DecisionOutcome.NOT_FOUND;
        if (t.getStatus() != TenancyStatus.REQUESTED) return DecisionOutcome.NOT_PENDING;
        if (!approve) {
            t.setStatus(TenancyStatus.REJECTED);
            publish(t, TenancyEventListener::onRejected);
            return DecisionOutcome.REJECTED;
        }
        boolean taken = tenancies.findByFlatId(t.getFlatId()).stream()
                .anyMatch(o -> o.getStatus() == TenancyStatus.APPROVED);
        if (taken) return DecisionOutcome.FLAT_TAKEN;
        t.setStatus(TenancyStatus.APPROVED);
        t.setApprovedAt(Instant.now());
        publish(t, TenancyEventListener::onApproved);
        return DecisionOutcome.APPROVED;
    }

    /** The tenant's current (or latest) tenancy. Landlord contact is hidden until APPROVED. */
    @Transactional(readOnly = true)
    public Optional<TenantHome> homeFor(Long tenantId) {
        return tenancies.findByTenantId(tenantId).stream()
                .filter(t -> t.getStatus() != TenancyStatus.ENDED)
                .max(Comparator.comparing(Tenancy::getId))
                .flatMap(t -> flats.findById(t.getFlatId()).flatMap(f -> buildings.findById(f.getBuildingId())
                        .map(b -> {
                            User owner = t.getStatus() == TenancyStatus.APPROVED
                                    ? users.findById(b.getOwnerId()).orElse(null) : null;
                            return new TenantHome(t.getStatus(), b.getName(), b.getBariCode(), f.getLabel(),
                                    f.getMonthlyRent(),
                                    owner != null && owner.getName() != null ? owner.getName() : (owner != null ? "Your landlord" : null),
                                    owner != null ? owner.getPhone() : null);
                        })));
    }

    /** Tells every listener; a failing listener never breaks the booking flow. */
    private void publish(Tenancy t, BiConsumer<TenancyEventListener, TenancyEvent> call) {
        TenancyEvent event = eventFor(t);
        for (TenancyEventListener l : listeners) {
            try {
                call.accept(l, event);
            } catch (RuntimeException ex) {
                log.warn("tenancy listener {} failed: {}", l.getClass().getSimpleName(), ex.toString());
            }
        }
    }

    private TenancyEvent eventFor(Tenancy t) {
        Flat f = flats.findById(t.getFlatId()).orElseThrow();
        Building b = buildings.findById(f.getBuildingId()).orElseThrow();
        return new TenancyEvent(t.getId(), phoneOf(t.getTenantId()), phoneOf(b.getOwnerId()), b.getName(),
                f.getLabel(), f.getMonthlyRent());
    }

    private String phoneOf(Long userId) {
        return users.findById(userId).map(User::getPhone).orElse(null);
    }

    private BuildingMatch toMatch(Building b) {
        List<FlatOption> options = flats.findByBuildingId(b.getId()).stream()
                .map(f -> new FlatOption(f.getId(), f.getLabel(), f.getMonthlyRent(), !isTaken(f.getId()))).toList();
        return new BuildingMatch(b.getId(), b.getName(), b.getBariCode(), b.getAddressNote(), options);
    }

    private boolean isTaken(Long flatId) {
        return tenancies.findByFlatId(flatId).stream().anyMatch(t -> ACTIVE.contains(t.getStatus()));
    }

    private static String normalizePhone(String q) {
        String d = q.replaceAll("[\\s-]", "");
        if (d.matches("01\\d{9}")) return "88" + d;
        if (d.matches("8801\\d{9}")) return d;
        if (d.matches("\\+8801\\d{9}")) return d.substring(1);
        return null;
    }
}
