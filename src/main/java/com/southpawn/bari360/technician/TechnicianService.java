package com.southpawn.bari360.technician;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.technician.TechnicianViews.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-focused service for the public technician directory, admin technician list, and job list views. */
@Service
@Transactional(readOnly = true)
public class TechnicianService {
    private final TechnicianRepository technicians;
    private final JobRepository jobs;
    private final UserRepository users;

    public TechnicianService(TechnicianRepository technicians, JobRepository jobs, UserRepository users) {
        this.technicians = technicians;
        this.jobs = jobs;
        this.users = users;
    }

    /** Verified technicians, optionally filtered by trade and area (blank = any). Highest trust score / rating first. */
    public List<TechnicianCard> search(String trade, String area) {
        List<Technician> list = technicians.findAll().stream()
                .filter(t -> t.getVerificationStatus() == VerificationStatus.VERIFIED)
                .filter(t -> blank(trade) || t.offersTrade(trade))
                .filter(t -> blank(area) || area.equalsIgnoreCase(t.getArea()))
                .sorted(Comparator.comparingDouble(Technician::getTrustScore)
                        .thenComparingDouble(Technician::getRating).reversed())
                .toList();
        return cards(list);
    }

    /** All technicians for admin/inspector review, optionally filtered by verification status. */
    public List<TechnicianCard> listForAdmin(VerificationStatus statusFilter) {
        List<Technician> list = technicians.findAll().stream()
                .filter(t -> statusFilter == null || t.getVerificationStatus() == statusFilter)
                .sorted(Comparator.comparing(Technician::getId).reversed())
                .toList();
        return cards(list);
    }

    public List<String> areas() {
        return technicians.findAll().stream()
                .filter(t -> t.getVerificationStatus() == VerificationStatus.VERIFIED)
                .map(Technician::getArea).filter(a -> !blank(a)).distinct().sorted().toList();
    }

    public Optional<TechnicianCard> find(Long id) {
        return technicians.findById(id).map(t -> cards(List.of(t)).get(0));
    }

    public Optional<TechnicianCard> findVerified(Long id) {
        return technicians.findById(id)
                .filter(t -> t.getVerificationStatus() == VerificationStatus.VERIFIED)
                .map(t -> cards(List.of(t)).get(0));
    }

    /** Jobs visible to the signed-in user: requester, building landlord, assigned technician, or admin/inspector. */
    public List<JobRow> jobsFor(SessionUser user) {
        boolean asTechnician = user.role() == Role.TECHNICIAN;
        List<Job> list;
        if (user.role() == Role.ADMIN || user.role() == Role.INSPECTOR) {
            list = jobs.findAll();
        } else if (asTechnician) {
            list = technicians.findByUserId(user.id())
                    .map(t -> jobs.findByTechnicianId(t.getId()).stream()
                            .filter(j -> !j.isAwaitingLandlord())
                            .toList())
                    .orElse(List.of());
        } else if (user.role() == Role.LANDLORD) {
            Map<Long, Job> merged = new LinkedHashMap<>();
            jobs.findByRequesterId(user.id()).forEach(j -> merged.put(j.getId(), j));
            jobs.findByLandlordId(user.id()).forEach(j -> merged.put(j.getId(), j));
            list = new ArrayList<>(merged.values());
        } else {
            list = jobs.findByRequesterId(user.id());
        }

        Map<Long, Technician> techs = technicians.findAllById(
                list.stream().map(Job::getTechnicianId).filter(Objects::nonNull).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Technician::getId, Function.identity()));
        Set<Long> userIds = new HashSet<>();
        list.forEach(j -> {
            userIds.add(j.getRequesterId());
            Technician t = techs.get(j.getTechnicianId());
            if (t != null) userIds.add(t.getUserId());
        });
        Map<Long, User> byId = users.findAllById(userIds).stream().collect(Collectors.toMap(User::getId, Function.identity()));

        return list.stream().sorted(Comparator.comparing(Job::getId).reversed()).map(j -> {
            Technician t = techs.get(j.getTechnicianId());
            Long otherId = asTechnician ? j.getRequesterId() : (t != null ? t.getUserId() : -1L);
            User other = byId.get(otherId);
            String name = other != null && !blank(other.getName()) ? other.getName()
                    : (asTechnician ? "Customer" : "Technician");
            return new JobRow(
                    j.getId(),
                    name,
                    t != null ? t.displayTrades() : "",
                    j.getDescription(),
                    j.getStatus(),
                    j.getLandlordApproval(),
                    j.getPrice(),
                    j.getRating());
        }).toList();
    }

    private List<TechnicianCard> cards(List<Technician> list) {
        Map<Long, User> byId = users.findAllById(list.stream().map(Technician::getUserId).toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return list.stream().map(t -> {
            User u = byId.get(t.getUserId());
            return new TechnicianCard(
                    t.getId(),
                    u != null && !blank(u.getName()) ? u.getName() : "Technician",
                    t.displayTrades(),
                    t.getArea(),
                    t.getRating(),
                    t.getTrustScore(),
                    t.getCompletedJobs(),
                    TrustScoreCalculator.isNewTechnician(t.getCompletedJobs()),
                    TrustScoreCalculator.isUnderReview(t),
                    t.getVerificationStatus() == VerificationStatus.VERIFIED,
                    t.isDemo(),
                    t.getVerificationStatus());
        }).toList();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
