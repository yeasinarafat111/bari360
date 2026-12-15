package com.southpawn.bari360.technician;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.technician.TechnicianViews.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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
    @Mock JobEventListener listener;

    TechnicianService service;
    Technician plumber, electrician, pending;

    @BeforeEach
    void setUp() {
        service = new TechnicianService(technicians, jobs, users, List.of(listener));
        plumber = tech(1L, 101L, "Plumber", "Mirpur", 4.2, VerificationStatus.VERIFIED);
        electrician = tech(2L, 102L, "Electrician", "Dhanmondi", 4.9, VerificationStatus.VERIFIED);
        pending = tech(3L, 103L, "Plumber", "Mirpur", 5.0, VerificationStatus.PENDING);
        when(technicians.findAll()).thenReturn(List.of(plumber, electrician, pending));
        when(technicians.findById(1L)).thenReturn(Optional.of(plumber));
        when(technicians.findByUserId(101L)).thenReturn(Optional.of(plumber));
        when(users.findAllById(any())).thenAnswer(i -> List.of(user(101L, "Rahim", "8801000000101"),
                user(102L, "Karim", "8801000000102")));
        when(users.findById(101L)).thenReturn(Optional.of(user(101L, "Rahim", "8801000000101")));
        when(users.findById(9L)).thenReturn(Optional.of(user(9L, "Customer", "8801700000009")));
    }

    private Technician tech(Long id, Long userId, String trade, String area, double rating, VerificationStatus v) {
        Technician t = new Technician();
        t.setId(id);
        t.setUserId(userId);
        t.setTrade(trade);
        t.setArea(area);
        t.setRating(rating);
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

    private Job job(Long id, JobStatus status) {
        Job j = new Job();
        j.setId(id);
        j.setRequesterId(9L);
        j.setTechnicianId(1L);
        j.setDescription("Leaking tap");
        j.setStatus(status);
        return j;
    }

    // ---- search
    @Test
    void searchShowsOnlyVerifiedBestRatedFirst() {
        List<TechnicianCard> all = service.search(null, null);
        assertEquals(2, all.size());
        assertEquals("Karim", all.get(0).name());
        assertTrue(all.stream().allMatch(TechnicianCard::verified));
    }

    @Test
    void searchFiltersByTradeAndAreaIgnoringCase() {
        assertEquals(1, service.search("plumber", "").size());
        assertEquals(1, service.search("PLUMBER", "mirpur").size());
        assertTrue(service.search("Plumber", "Dhanmondi").isEmpty());
        assertTrue(service.search("Solar", null).isEmpty());
    }

    @Test
    void areasAreDistinctAndSorted() {
        assertEquals(List.of("Dhanmondi", "Mirpur"), service.areas());
    }

    // ---- book
    @Test
    void bookSavesTrimmedJobAndFiresBookedEvent() {
        assertEquals(BookOutcome.BOOKED, service.book(9L, 1L, "  Leaking tap  "));
        ArgumentCaptor<Job> saved = ArgumentCaptor.forClass(Job.class);
        verify(jobs).save(saved.capture());
        assertEquals("Leaking tap", saved.getValue().getDescription());
        assertEquals(9L, saved.getValue().getRequesterId());
        assertEquals(1L, saved.getValue().getTechnicianId());
        assertEquals(JobStatus.REQUESTED, saved.getValue().getStatus());

        ArgumentCaptor<JobEvent> ev = ArgumentCaptor.forClass(JobEvent.class);
        verify(listener).onBooked(ev.capture());
        assertEquals("8801700000009", ev.getValue().requesterPhone());
        assertEquals("8801000000101", ev.getValue().technicianPhone());
        assertEquals("Rahim", ev.getValue().technicianName());
        assertEquals("Plumber", ev.getValue().trade());
        assertEquals(JobStatus.REQUESTED, ev.getValue().status());
        verify(listener, never()).onStatusChanged(any());
    }

    @Test
    void bookUnknownTechnician() {
        assertEquals(BookOutcome.NO_SUCH_TECHNICIAN, service.book(9L, 77L, "x"));
        assertEquals(BookOutcome.NO_SUCH_TECHNICIAN, service.book(9L, null, "x"));
        verify(jobs, never()).save(any());
        verifyNoInteractions(listener);
    }

    @Test
    void failingListenerDoesNotBreakBooking() {
        doThrow(new IllegalStateException("sms down")).when(listener).onBooked(any());
        assertEquals(BookOutcome.BOOKED, service.book(9L, 1L, "Leaking tap"));
    }

    // ---- status change
    @Test
    void assignedTechnicianChangesStatusAndEventFires() {
        Job j = job(5L, JobStatus.REQUESTED);
        when(jobs.findById(5L)).thenReturn(Optional.of(j));
        assertEquals(StatusOutcome.CHANGED, service.changeStatus(101L, 5L, JobStatus.ACCEPTED));
        assertEquals(JobStatus.ACCEPTED, j.getStatus());
        ArgumentCaptor<JobEvent> ev = ArgumentCaptor.forClass(JobEvent.class);
        verify(listener).onStatusChanged(ev.capture());
        assertEquals(JobStatus.ACCEPTED, ev.getValue().status());
        assertEquals(5L, ev.getValue().jobId());
    }

    @Test
    void otherTechnicianCannotChangeStatus() {
        Job j = job(5L, JobStatus.REQUESTED);
        when(jobs.findById(5L)).thenReturn(Optional.of(j));
        when(technicians.findByUserId(102L)).thenReturn(Optional.of(electrician));
        assertEquals(StatusOutcome.NOT_FOUND, service.changeStatus(102L, 5L, JobStatus.ACCEPTED));
        assertEquals(StatusOutcome.NOT_FOUND, service.changeStatus(555L, 5L, JobStatus.ACCEPTED));
        assertEquals(JobStatus.REQUESTED, j.getStatus());
        verifyNoInteractions(listener);
    }

    @Test
    void finishedJobsAreFinalAndSameStatusIsIgnored() {
        Job done = job(5L, JobStatus.DONE);
        when(jobs.findById(5L)).thenReturn(Optional.of(done));
        assertEquals(StatusOutcome.NOT_ALLOWED, service.changeStatus(101L, 5L, JobStatus.CANCELLED));
        Job open = job(6L, JobStatus.ACCEPTED);
        when(jobs.findById(6L)).thenReturn(Optional.of(open));
        assertEquals(StatusOutcome.NOT_ALLOWED, service.changeStatus(101L, 6L, JobStatus.ACCEPTED));
        verifyNoInteractions(listener);
    }

    @Test
    void unknownJob() {
        when(jobs.findById(5L)).thenReturn(Optional.empty());
        assertEquals(StatusOutcome.NOT_FOUND, service.changeStatus(101L, 5L, JobStatus.DONE));
    }
}
