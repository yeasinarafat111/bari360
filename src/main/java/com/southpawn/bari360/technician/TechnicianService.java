package com.southpawn.bari360.technician;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.technician.TechnicianViews.*;
import java.util.*;
import java.util.function.BiConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class TechnicianService {
    private static final Logger log = LoggerFactory.getLogger(TechnicianService.class);
    private final TechnicianRepository technicians;
    private final JobRepository jobs;
    private final UserRepository users;
    private final List<JobEventListener> listeners;

    public TechnicianService(TechnicianRepository technicians, JobRepository jobs, UserRepository users,
                             List<JobEventListener> listeners) {
        this.listeners = listeners;
        this.technicians = technicians;
        this.jobs = jobs;
        this.users = users;
    }

    /** Verified technicians, optionally filtered by trade and area (blank = any). Best rated first. */
    @Transactional(readOnly = true)
    public List<TechnicianCard> search(String trade, String area) {
        List<Technician> list = technicians.findAll().stream()
                .filter(t -> t.getVerificationStatus() == VerificationStatus.VERIFIED)
                .filter(t -> blank(trade) || trade.equalsIgnoreCase(t.getTrade()))
                .filter(t -> blank(area) || area.equalsIgnoreCase(t.getArea()))
                .sorted(Comparator.comparingDouble(Technician::getRating).reversed()).toList();
        return cards(list);
    }

    @Transactional(readOnly = true)
    public List<String> areas() {
        return technicians.findAll().stream().map(Technician::getArea).filter(a -> !blank(a)).distinct().sorted().toList();
    }

    @Transactional(readOnly = true)
    public Optional<TechnicianCard> find(Long id) {
        return technicians.findById(id).map(t -> cards(List.of(t)).get(0));
    }

    public BookOutcome book(Long requesterId, Long technicianId, String description) {
        if (technicianId == null || technicians.findById(technicianId).isEmpty()) return BookOutcome.NO_SUCH_TECHNICIAN;
        Job j = new Job();
        j.setRequesterId(requesterId);
        j.setTechnicianId(technicianId);
        j.setDescription(description.trim());
        jobs.save(j);
        publish(j, JobEventListener::onBooked);
        return BookOutcome.BOOKED;
    }

    /** Only the assigned technician may move a job forward; finished or cancelled jobs are final. */
    public StatusOutcome changeStatus(Long technicianUserId, Long jobId, JobStatus newStatus) {
        Optional<Job> found = jobs.findById(jobId);
        if (found.isEmpty()) return StatusOutcome.NOT_FOUND;
        Job j = found.get();
        boolean assigned = technicians.findByUserId(technicianUserId)
                .map(t -> t.getId().equals(j.getTechnicianId())).orElse(false);
        if (!assigned) return StatusOutcome.NOT_FOUND;
        if (j.getStatus() == JobStatus.DONE || j.getStatus() == JobStatus.CANCELLED || j.getStatus() == newStatus)
            return StatusOutcome.NOT_ALLOWED;
        j.setStatus(newStatus);
        publish(j, JobEventListener::onStatusChanged);
        return StatusOutcome.CHANGED;
    }

    /** Tells every listener; a failing listener never breaks the flow. */
    private void publish(Job j, BiConsumer<JobEventListener, JobEvent> call) {
        JobEvent event = eventFor(j);
        for (JobEventListener l : listeners) {
            try {
                call.accept(l, event);
            } catch (RuntimeException ex) {
                log.warn("job listener {} failed: {}", l.getClass().getSimpleName(), ex.toString());
            }
        }
    }

    private JobEvent eventFor(Job j) {
        Technician t = technicians.findById(j.getTechnicianId()).orElseThrow();
        User techUser = users.findById(t.getUserId()).orElse(null);
        String requesterPhone = users.findById(j.getRequesterId()).map(User::getPhone).orElse(null);
        return new JobEvent(j.getId(), requesterPhone, techUser != null ? techUser.getPhone() : null,
                techUser != null ? techUser.getName() : null, t.getTrade(), j.getStatus());
    }

    /** Jobs a landlord/tenant requested, or jobs assigned to a technician. */
    @Transactional(readOnly = true)
    public List<JobRow> jobsFor(SessionUser user) {
        boolean asTechnician = user.role() == Role.TECHNICIAN;
        List<Job> list = asTechnician
                ? technicians.findByUserId(user.id()).map(t -> jobs.findByTechnicianId(t.getId())).orElse(List.of())
                : jobs.findByRequesterId(user.id());
        Map<Long, Technician> techs = technicians.findAllById(
                list.stream().map(Job::getTechnicianId).filter(Objects::nonNull).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Technician::getId, Function.identity()));
        Set<Long> userIds = new HashSet<>();
        list.forEach(j -> userIds.add(asTechnician ? j.getRequesterId()
                : Optional.ofNullable(techs.get(j.getTechnicianId())).map(Technician::getUserId).orElse(-1L)));
        Map<Long, User> byId = users.findAllById(userIds).stream().collect(Collectors.toMap(User::getId, Function.identity()));
        return list.stream().sorted(Comparator.comparing(Job::getId).reversed()).map(j -> {
            Technician t = techs.get(j.getTechnicianId());
            Long otherId = asTechnician ? j.getRequesterId() : (t != null ? t.getUserId() : -1L);
            User other = byId.get(otherId);
            String name = other != null && other.getName() != null ? other.getName() : (asTechnician ? "Customer" : "Technician");
            return new JobRow(j.getId(), name, t != null ? t.getTrade() : "", j.getDescription(), j.getStatus(), j.getPrice());
        }).toList();
    }

    private List<TechnicianCard> cards(List<Technician> list) {
        Map<Long, User> byId = users.findAllById(list.stream().map(Technician::getUserId).toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return list.stream().map(t -> {
            User u = byId.get(t.getUserId());
            return new TechnicianCard(t.getId(), u != null && u.getName() != null ? u.getName() : "Technician",
                    t.getTrade(), t.getArea(), t.getRating(),
                    t.getVerificationStatus() == VerificationStatus.VERIFIED, t.isDemo());
        }).toList();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
