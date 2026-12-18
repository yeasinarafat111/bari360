package com.southpawn.bari360.technician;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.technician.TechnicianViews.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TechnicianServiceTest {
    @Mock TechnicianRepository technicians;
    @Mock JobRepository jobs;
    @Mock UserRepository users;

    TechnicianService service;
    Technician plumber, electrician, applied;

    @BeforeEach
    void setUp() {
        service = new TechnicianService(technicians, jobs, users);
        plumber = tech(1L, 101L, "Plumber", "Mirpur", 4.2, 4.4, 2, VerificationStatus.VERIFIED);
        electrician = tech(2L, 102L, "Electrician, AC", "Dhanmondi", 4.9, 4.9, 10, VerificationStatus.VERIFIED);
        applied = tech(3L, 103L, "Plumber", "Mirpur", 5.0, 5.0, 0, VerificationStatus.APPLIED);
        when(technicians.findAll()).thenReturn(List.of(plumber, electrician, applied));
        when(technicians.findById(1L)).thenReturn(Optional.of(plumber));
        when(technicians.findByUserId(101L)).thenReturn(Optional.of(plumber));
        when(users.findAllById(any())).thenAnswer(i -> List.of(
                user(101L, "Rahim", "8801000000101"),
                user(102L, "Karim", "8801000000102"),
                user(103L, "Applicant", "8801000000103")));
    }

    private Technician tech(Long id, Long userId, String trades, String area, double rating,
                            double trust, int completed, VerificationStatus v) {
        Technician t = new Technician();
        t.setId(id);
        t.setUserId(userId);
        t.setTrade(trades.split(",")[0].trim());
        t.setTrades(trades);
        t.setArea(area);
        t.setRating(rating);
        t.setTrustScore(trust);
        t.setCompletedJobs(completed);
        t.setVerificationStatus(v);
        return t;
    }

    private User user(Long id, String name, String phone) {
        User u = new User();
        u.setId(id);
        u.setName(name);
        u.setPhone(phone);
        return u;
    }

    @Test
    void searchShowsOnlyVerifiedHighestTrustFirstWithNewBadge() {
        List<TechnicianCard> all = service.search(null, null);
        assertEquals(2, all.size());
        assertEquals("Karim", all.get(0).name());
        assertFalse(all.get(0).isNew());
        assertEquals("Rahim", all.get(1).name());
        assertTrue(all.get(1).isNew());
        assertTrue(all.get(1).underReview());
        assertTrue(all.stream().allMatch(TechnicianCard::verified));
    }

    @Test
    void searchMatchesMultiTradeAndAreaIgnoringCase() {
        assertEquals(1, service.search("plumber", "").size());
        assertEquals(1, service.search("ac", "dhanmondi").size());
        assertTrue(service.search("Plumber", "Dhanmondi").isEmpty());
        assertTrue(service.search("Solar", null).isEmpty());
    }

    @Test
    void areasAreDistinctAndSortedFromVerifiedOnly() {
        assertEquals(List.of("Dhanmondi", "Mirpur"), service.areas());
    }

    @Test
    void technicianDoesNotSeeJobsStillAwaitingLandlordApproval() {
        Job waiting = new Job();
        waiting.setId(10L);
        waiting.setRequesterId(9L);
        waiting.setTechnicianId(1L);
        waiting.setLandlordApproval(LandlordApproval.PENDING);

        Job ready = new Job();
        ready.setId(11L);
        ready.setRequesterId(9L);
        ready.setTechnicianId(1L);
        ready.setLandlordApproval(LandlordApproval.LANDLORD_PAYS);

        when(jobs.findByTechnicianId(1L)).thenReturn(List.of(waiting, ready));
        List<JobRow> rows = service.jobsFor(new SessionUser(101L, "8801000000101", Role.TECHNICIAN));
        assertEquals(1, rows.size());
        assertEquals(11L, rows.get(0).id());
    }
}
