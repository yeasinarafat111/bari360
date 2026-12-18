package com.southpawn.bari360;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.southpawn.bari360.auth.*;
import com.southpawn.bari360.technician.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TechTrustPagesTest {
    private static final byte[] PNG = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired TechnicianRepository technicians;
    @Autowired JobRepository jobs;
    @Autowired EvidenceFileRepository evidenceFiles;

    private MockHttpSession session(User u) {
        MockHttpSession s = new MockHttpSession();
        s.setAttribute(SessionUser.KEY, new SessionUser(u.getId(), u.getPhone(), u.getRole()));
        return s;
    }

    private User saveUser(String phone, String name, Role role) {
        User u = new User();
        u.setPhone(phone);
        u.setName(name);
        u.setRole(role);
        u.setVerified(true);
        return users.save(u);
    }

    @Test
    void adminAreaIsRestrictedToAdminAndInspector() throws Exception {
        User tenant = saveUser("8801999000001", "Tenant", Role.TENANT);
        User admin = saveUser("8801999000002", "Admin", Role.ADMIN);
        User inspector = saveUser("8801999000003", "Inspector", Role.INSPECTOR);

        mvc.perform(get("/admin").session(session(tenant))).andExpect(status().isForbidden());
        mvc.perform(get("/admin").session(session(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Bari360 Admin")));
        mvc.perform(get("/admin/technicians").session(session(inspector)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Demo Salma")));
    }

    @Test
    void onboardingFlowAndEvidenceAuthorisation() throws Exception {
        User applicant = saveUser("8801999000010", "New Tech", Role.TECHNICIAN);
        User outsider = saveUser("8801999000011", "Outsider", Role.TENANT);
        User admin = saveUser("8801999000012", "Admin User", Role.ADMIN);

        mvc.perform(get("/technicians/apply").session(session(applicant)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Apply as a technician")));

        MockMultipartFile nid = new MockMultipartFile("nidPhoto", "nid.png", "image/png", PNG);
        MockMultipartFile selfie = new MockMultipartFile("selfiePhoto", "selfie.png", "image/png", PNG);

        mvc.perform(multipart("/technicians/apply")
                        .file(nid)
                        .file(selfie)
                        .param("trades", "AC")
                        .param("area", "Banani")
                        .param("nidNumber", "1990123456789")
                        .param("ref1Name", "Ref One")
                        .param("ref1Phone", "01711111111")
                        .param("ref2Name", "Ref Two")
                        .param("ref2Phone", "01822222222")
                        .session(session(applicant)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/technicians/apply"));

        Technician tech = technicians.findByUserId(applicant.getId()).orElseThrow();
        Long nidPhotoId = tech.getNidPhotoId();

        // Owner & Admin can view evidence; outsider gets 403
        mvc.perform(get("/evidence/" + nidPhotoId).session(session(applicant))).andExpect(status().isOk());
        mvc.perform(get("/evidence/" + nidPhotoId).session(session(admin))).andExpect(status().isOk());
        mvc.perform(get("/evidence/" + nidPhotoId).session(session(outsider))).andExpect(status().isForbidden());

        // Admin walks through DOCS_CHECKED -> SKILL_TEST_PASSED -> VERIFIED + training
        mvc.perform(post("/admin/technicians/" + tech.getId() + "/docs-checked").session(session(admin)))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/admin/technicians/" + tech.getId() + "/skill-test")
                        .param("testDate", "2026-12-18")
                        .param("inspectorName", "Admin User")
                        .param("trade", "AC")
                        .param("score", "90")
                        .param("passed", "true")
                        .param("notes", "Great")
                        .session(session(admin)))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/admin/technicians/" + tech.getId() + "/verify").session(session(admin)))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/admin/technicians/" + tech.getId() + "/training")
                        .param("trainingDate", "2026-12-18")
                        .param("topic", "AC Safety")
                        .param("inspectorName", "Admin User")
                        .session(session(admin)))
                .andExpect(status().is3xxRedirection());

        mvc.perform(get("/admin/technicians/" + tech.getId()).session(session(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("AC Safety")));
    }

    @Test
    void demoAcJobsExistInEveryStateAndRenderDetailPage() throws Exception {
        User landlord = users.findByPhone("8801000000010").orElseThrow();
        for (JobStatus st : JobStatus.values()) {
            Job job = jobs.findAll().stream().filter(j -> j.getStatus() == st).findFirst().orElseThrow(
                    () -> new AssertionError("Missing demo job in status " + st));
            mvc.perform(get("/jobs/" + job.getId()).session(session(landlord)))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Ask to see the gauge reading before agreeing to a refill.")));
        }
    }
}
