package com.southpawn.bari360.technician;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.notify.Notifier;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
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
class TechnicianOnboardingServiceTest {
    @Mock TechnicianRepository technicians;
    @Mock TechnicianReferenceRepository references;
    @Mock SkillTestRecordRepository skillTests;
    @Mock TrainingRecordRepository trainings;
    @Mock EvidenceFileRepository evidenceFiles;
    @Mock UserRepository users;
    @Mock EvidenceStorage storage;
    @Mock com.southpawn.bari360.notify.Notifier sms;

    TechnicianOnboardingService service;
    User applicant;

    @BeforeEach
    void setUp() {
        service = new TechnicianOnboardingService(technicians, references, skillTests, trainings,
                evidenceFiles, users, storage, sms);
        applicant = new User();
        applicant.setId(50L);
        applicant.setName("Arif");
        applicant.setPhone("8801700000050");
        applicant.setRole(Role.TENANT);

        when(users.findById(50L)).thenReturn(Optional.of(applicant));
        AtomicLong ids = new AtomicLong(10);
        when(technicians.save(any())).thenAnswer(i -> {
            Technician t = i.getArgument(0);
            if (t.getId() == null) t.setId(ids.incrementAndGet());
            return t;
        });
        when(evidenceFiles.save(any())).thenAnswer(i -> {
            EvidenceFile ef = i.getArgument(0);
            if (ef.getId() == null) ef.setId(ids.incrementAndGet());
            return ef;
        });
        when(skillTests.save(any())).thenAnswer(i -> i.getArgument(0));
        when(trainings.save(any())).thenAnswer(i -> i.getArgument(0));
        when(storage.store(any())).thenReturn(new EvidenceStorage.StoredFile("rand.png", "image/png", 100));
        when(references.findByTechnicianId(any())).thenReturn(List.of());
        when(references.findByCodeIgnoreCase(any())).thenReturn(Optional.empty());
    }

    @Test
    void applySavesPhotosCreatesTwoReferencesAndSendsSms() {
        MockMultipartFile nid = new MockMultipartFile("nidPhoto", "nid.png", "image/png", LocalDiskEvidenceStorageTest.PNG);
        MockMultipartFile selfie = new MockMultipartFile("selfiePhoto", "selfie.png", "image/png", LocalDiskEvidenceStorageTest.PNG);

        Technician t = service.apply(50L, new TechnicianOnboardingService.ApplyCommand(
                List.of("AC", "Electrician"), "Uttara", "1990123456789", nid, selfie, null,
                "Ref One", "01711111111", "Ref Two", "01822222222"));

        assertEquals(VerificationStatus.APPLIED, t.getVerificationStatus());
        assertEquals("AC, Electrician", t.getTrades());
        assertEquals("6789", t.getNidLast4());
        assertNotNull(t.getNidPhotoId());
        assertNotNull(t.getSelfiePhotoId());
        verify(references, times(2)).save(any(TechnicianReference.class));
        verify(sms).notify(eq("8801711111111"), contains("bari360 ref "));
        verify(sms).notify(eq("8801822222222"), contains("bari360 ref "));
    }

    @Test
    void confirmReferenceMatchesPhoneAndCode() {
        TechnicianReference ref = new TechnicianReference();
        ref.setTechnicianId(11L);
        ref.setPhone("8801711111111");
        ref.setCode("ABC123");
        when(references.findByCodeIgnoreCase("ABC123")).thenReturn(Optional.of(ref));

        assertFalse(service.confirmReference("8801999999999", "ABC123"));
        assertTrue(service.confirmReference("01711111111", "abc123"));
        assertTrue(ref.isConfirmed());
    }

    @Test
    void statusFlowRequiresOrderAppliedDocsSkillTestVerified() {
        Technician t = new Technician();
        t.setId(11L);
        t.setUserId(50L);
        t.setVerificationStatus(VerificationStatus.APPLIED);
        when(technicians.findById(11L)).thenReturn(Optional.of(t));

        // Cannot skip directly to skill test or verify
        assertThrows(IllegalStateException.class, () -> service.verify(11L));
        assertThrows(IllegalStateException.class, () ->
                service.recordSkillTest(11L, LocalDate.now(), 1L, "Insp", "AC", 85, "Good", true));

        service.markDocsChecked(11L);
        assertEquals(VerificationStatus.DOCS_CHECKED, t.getVerificationStatus());

        service.recordSkillTest(11L, LocalDate.now(), 1L, "Insp", "AC", 88, "Strong gauge skills", true);
        assertEquals(VerificationStatus.SKILL_TEST_PASSED, t.getVerificationStatus());

        service.verify(11L);
        assertEquals(VerificationStatus.VERIFIED, t.getVerificationStatus());
        assertEquals(Role.TECHNICIAN, applicant.getRole());

        TrainingRecord tr = service.addTraining(11L, LocalDate.now(), "AC Safety", 1L, "Insp", "Done");
        assertEquals("AC Safety", tr.getTopic());
    }

    @Test
    void rejectRequiresReasonAndBlocksVerified() {
        Technician t = new Technician();
        t.setId(11L);
        t.setUserId(50L);
        t.setVerificationStatus(VerificationStatus.APPLIED);
        when(technicians.findById(11L)).thenReturn(Optional.of(t));

        assertThrows(IllegalArgumentException.class, () -> service.reject(11L, "  "));
        service.reject(11L, "Blurry NID");
        assertEquals(VerificationStatus.REJECTED, t.getVerificationStatus());
        assertEquals("Blurry NID", t.getRejectionReason());
    }
}
