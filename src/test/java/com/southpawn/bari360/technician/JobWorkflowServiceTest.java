package com.southpawn.bari360.technician;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.building.*;
import com.southpawn.bari360.tenancy.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class JobWorkflowServiceTest {
    @Mock JobRepository jobs;
    @Mock TechnicianRepository technicians;
    @Mock UserRepository users;
    @Mock TenancyRepository tenancies;
    @Mock FlatRepository flats;
    @Mock BuildingRepository buildings;
    @Mock EvidenceFileRepository evidenceFiles;
    @Mock ExtraWorkRequestRepository extraWorks;
    @Mock EvidenceStorage storage;
    @Mock JobEventListener listener;

    JobWorkflowService service;
    Technician acTech;
    User landlord, tenant, techUser;
    Map<Long, Job> jobStore = new HashMap<>();
    List<EvidenceFile> storedEvidence = new ArrayList<>();
    Map<Long, ExtraWorkRequest> extraStore = new HashMap<>();

    @BeforeEach
    void setUp() {
        service = new JobWorkflowService(jobs, technicians, users, tenancies, flats, buildings,
                evidenceFiles, extraWorks, storage, List.of(listener));

        landlord = user(1L, "Landlord", "8801700000001", Role.LANDLORD);
        tenant = user(2L, "Tenant", "8801700000002", Role.TENANT);
        techUser = user(3L, "Salma", "8801700000003", Role.TECHNICIAN);

        acTech = new Technician();
        acTech.setId(10L);
        acTech.setUserId(3L);
        acTech.setTrade("AC");
        acTech.setTrades("AC");
        acTech.setVerificationStatus(VerificationStatus.VERIFIED);

        when(users.findById(1L)).thenReturn(Optional.of(landlord));
        when(users.findById(2L)).thenReturn(Optional.of(tenant));
        when(users.findById(3L)).thenReturn(Optional.of(techUser));
        when(technicians.findById(10L)).thenReturn(Optional.of(acTech));
        when(technicians.findByUserId(3L)).thenReturn(Optional.of(acTech));

        AtomicLong seq = new AtomicLong(100);
        when(jobs.save(any())).thenAnswer(i -> {
            Job j = i.getArgument(0);
            if (j.getId() == null) j.setId(seq.incrementAndGet());
            jobStore.put(j.getId(), j);
            return j;
        });
        when(jobs.findById(any())).thenAnswer(i -> Optional.ofNullable(jobStore.get(i.getArgument(0))));
        when(jobs.findByTechnicianId(10L)).thenAnswer(i -> new ArrayList<>(jobStore.values()));

        when(storage.store(any())).thenReturn(new EvidenceStorage.StoredFile("k.png", "image/png", 50));
        when(evidenceFiles.save(any())).thenAnswer(i -> {
            EvidenceFile ef = i.getArgument(0);
            if (ef.getId() == null) ef.setId(seq.incrementAndGet());
            storedEvidence.add(ef);
            return ef;
        });
        when(evidenceFiles.findByJobIdAndKind(any(), any())).thenAnswer(i -> {
            Long jid = i.getArgument(0);
            EvidenceKind kind = i.getArgument(1);
            return storedEvidence.stream().filter(e -> jid.equals(e.getJobId()) && kind == e.getKind()).toList();
        });

        when(extraWorks.save(any())).thenAnswer(i -> {
            ExtraWorkRequest ew = i.getArgument(0);
            if (ew.getId() == null) ew.setId(seq.incrementAndGet());
            extraStore.put(ew.getId(), ew);
            return ew;
        });
        when(extraWorks.findById(any())).thenAnswer(i -> Optional.ofNullable(extraStore.get(i.getArgument(0))));
    }

    private User user(Long id, String name, String phone, Role role) {
        User u = new User();
        u.setId(id);
        u.setName(name);
        u.setPhone(phone);
        u.setRole(role);
        return u;
    }

    @Test
    void tenantRentalRequestGoesToLandlordFirstThenTechnician() {
        Tenancy tenancy = new Tenancy();
        tenancy.setTenantId(2L);
        tenancy.setFlatId(20L);
        tenancy.setStatus(TenancyStatus.APPROVED);
        Flat flat = new Flat();
        flat.setId(20L);
        flat.setBuildingId(30L);
        Building building = new Building();
        building.setId(30L);
        building.setOwnerId(1L);

        when(tenancies.findByTenantId(2L)).thenReturn(List.of(tenancy));
        when(flats.findById(20L)).thenReturn(Optional.of(flat));
        when(buildings.findById(30L)).thenReturn(Optional.of(building));

        Job job = service.requestJob(2L, 10L, "AC leaking water");
        assertTrue(job.isAwaitingLandlord());
        assertEquals(1L, job.getLandlordId());
        verify(listener).onLandlordApprovalNeeded(any());
        verify(listener, never()).onBooked(any());

        // Technician cannot quote while awaiting landlord
        assertThrows(IllegalStateException.class, () -> service.quote(3L, job.getId(), "AC_SERVICING", null));

        // Landlord approves (landlord pays)
        service.landlordDecide(1L, job.getId(), LandlordApproval.LANDLORD_PAYS);
        assertFalse(job.isAwaitingLandlord());
        verify(listener).onLandlordApproved(any());

        // Now technician can quote
        service.quote(3L, job.getId(), "AC_SERVICING", null);
        assertEquals(JobStatus.QUOTED, job.getStatus());
        assertEquals(new BigDecimal("800.00"), job.getPrice());
    }

    @Test
    void fullJobLifecycleWithCodesPhotosExtraWorkAcGaugeAndRating() {
        when(tenancies.findByTenantId(any())).thenReturn(List.of());
        Job job = service.requestJob(1L, 10L, "Split AC not cooling");
        assertEquals(JobStatus.REQUESTED, job.getStatus());

        // Quote from rate card
        service.quote(3L, job.getId(), "AC_SERVICING", null);
        assertEquals(JobStatus.QUOTED, job.getStatus());

        // Customer accepts -> 4-digit start code
        service.acceptQuote(1L, job.getId());
        assertEquals(JobStatus.ACCEPTED, job.getStatus());
        assertNotNull(job.getStartCode());
        assertEquals(4, job.getStartCode().length());

        // Wrong start code rejected
        assertThrows(IllegalArgumentException.class, () -> service.startJob(3L, job.getId(), "0000", List.of()));

        // Right start code + before photo -> STARTED + 4-digit finish code
        MockMultipartFile before = new MockMultipartFile("before", "b.png", "image/png", LocalDiskEvidenceStorageTest.PNG);
        service.startJob(3L, job.getId(), job.getStartCode(), List.of(before));
        assertEquals(JobStatus.STARTED, job.getStatus());
        assertNotNull(job.getFinishCode());

        // AC gas refill extra work requires gauge photo + room temperature
        assertThrows(IllegalArgumentException.class, () ->
                service.raiseExtraWork(3L, job.getId(), "Gas refill", BigDecimal.valueOf(2500),
                        true, null, null, List.of()));
        MockMultipartFile gauge = new MockMultipartFile("gauge", "g.png", "image/png", LocalDiskEvidenceStorageTest.PNG);
        ExtraWorkRequest ew = service.raiseExtraWork(3L, job.getId(), "R410A gas refill", BigDecimal.valueOf(2500),
                true, BigDecimal.valueOf(29.5), gauge, List.of());
        assertEquals(ExtraWorkStatus.PENDING, ew.getStatus());
        assertNotNull(ew.getGaugePhotoId());

        // Customer approves extra work -> price increases + SMS both ways
        service.decideExtraWork(1L, ew.getId(), true);
        assertEquals(ExtraWorkStatus.APPROVED, ew.getStatus());
        assertEquals(new BigDecimal("3300.00"), job.getPrice());
        verify(listener).onExtraWorkDecided(any());

        // Complete requires after photo and matching finish code
        assertThrows(IllegalArgumentException.class, () ->
                service.completeJob(3L, job.getId(), job.getFinishCode(), List.of(), List.of()));
        MockMultipartFile after = new MockMultipartFile("after", "a.png", "image/png", LocalDiskEvidenceStorageTest.PNG);
        service.completeJob(3L, job.getId(), job.getFinishCode(), List.of(), List.of(after));
        assertEquals(JobStatus.COMPLETED, job.getStatus());

        // Cannot rate before CLOSED
        assertThrows(IllegalStateException.class, () -> service.rateJob(1L, job.getId(), 5, "Great"));

        // Close -> CLOSED + rate
        service.closeJob(1L, job.getId());
        assertEquals(JobStatus.CLOSED, job.getStatus());
        verify(listener).onClosed(any());

        service.rateJob(1L, job.getId(), 5, "Great work");
        assertEquals(5, job.getRating());
        assertEquals(5.0, acTech.getRating());
        assertEquals(5.0, acTech.getTrustScore());
        assertEquals(1, acTech.getCompletedJobs());
    }
}
