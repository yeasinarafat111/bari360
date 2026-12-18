package com.southpawn.bari360;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.southpawn.bari360.applink.SmsSender;
import com.southpawn.bari360.auth.*;
import com.southpawn.bari360.payment.*;
import com.southpawn.bari360.technician.*;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** The payment, dispute, payout and inspection pages, end to end through the controllers. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {"BARI360_UPLOAD_DIR=target/test-uploads", "bari360.pay.bank-name=Test Bank",
        "bari360.pay.bank-account-number=9876543210", "bari360.pay.bkash=01700000099"})
class PaymentPagesTest {
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired TechnicianRepository technicians;
    @Autowired JobWorkflowService workflow;
    @Autowired JobRepository jobs;
    @Autowired PaymentRepository payments;
    @Autowired DisputeRepository disputeRepo;
    @Autowired DisputePhotoRepository photoRepo;
    @Autowired EvidenceFileRepository evidenceFiles;
    @MockitoBean SmsSender sms;

    User customer, techUser, admin, inspector, stranger;
    Technician tech;
    MockHttpSession customerS, techS, adminS, inspectorS, strangerS;
    Job job;

    User user(String phone, String name, Role role) {
        User u = new User();
        u.setPhone(phone);
        u.setName(name);
        u.setRole(role);
        return users.save(u);
    }

    MockHttpSession session(User u) {
        MockHttpSession s = new MockHttpSession();
        s.setAttribute(SessionUser.KEY, new SessionUser(u.getId(), u.getPhone(), u.getRole()));
        return s;
    }

    @BeforeEach
    void setUp() {
        when(sms.send(anyString(), anyString())).thenReturn(true);
        customer = user("8801911100001", "Cora Customer", Role.TENANT);
        techUser = user("8801911100002", "Tariq Tech", Role.TECHNICIAN);
        admin = user("8801911100003", "Ada Admin", Role.ADMIN);
        inspector = user("8801911100004", "Ina Inspector", Role.INSPECTOR);
        stranger = user("8801911100005", "Sam Stranger", Role.TENANT);
        tech = new Technician();
        tech.setUserId(techUser.getId());
        tech.setTrade("AC");
        tech.setVerificationStatus(VerificationStatus.VERIFIED);
        technicians.save(tech);
        customerS = session(customer);
        techS = session(techUser);
        adminS = session(admin);
        inspectorS = session(inspector);
        strangerS = session(stranger);
        job = workflow.requestJob(customer.getId(), tech.getId(), "AC is not cooling");
    }

    Payment payment() {
        return payments.findByJobIdOrderByIdAsc(job.getId()).get(0);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static List<org.springframework.web.multipart.MultipartFile> files() {
        return (List) List.of(new MockMultipartFile("photos", "p.png", "image/png", PNG));
    }

    /** Quote and accept with the real workflow; the payment appears through the job event. */
    void quoteAndAccept() {
        workflow.quote(techUser.getId(), job.getId(), null, new java.math.BigDecimal("2500"));
        workflow.acceptQuote(customer.getId(), job.getId());
    }

    void acceptAndPay() throws Exception {
        quoteAndAccept();
        mvc.perform(post("/jobs/" + job.getId() + "/payments/" + payment().getId() + "/reference")
                .param("method", "BKASH").param("reference", "BK123456789").session(customerS))
                .andExpect(redirectedUrl("/jobs/" + job.getId()));
        mvc.perform(post("/admin/payments/" + payment().getId() + "/confirm").session(adminS))
                .andExpect(redirectedUrl("/admin/payments"));
    }

    void doneAndClosed() {
        Job j = jobs.findById(job.getId()).orElseThrow();
        workflow.startJob(techUser.getId(), j.getId(), j.getStartCode(), files());
        workflow.completeJob(techUser.getId(), j.getId(), jobs.findById(j.getId()).orElseThrow().getFinishCode(), files(), files());
        workflow.closeJob(customer.getId(), j.getId());
    }

    @Test
    void acceptedJobShowsThePaySecurelyCardWithADisabledOnlineOption() throws Exception {
        quoteAndAccept();
        mvc.perform(get("/jobs/" + job.getId()).session(customerS)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Pay securely")))
                .andExpect(content().string(containsString("Online card and mobile payment - coming soon")))
                .andExpect(content().string(containsString("aria-disabled=\"true\"")))
                .andExpect(content().string(containsString("Pay by bank transfer or bKash to Bari360")))
                .andExpect(content().string(containsString("9876543210")))
                .andExpect(content().string(containsString("01700000099")))
                .andExpect(content().string(containsString("B360-")))
                .andExpect(content().string(containsString("Awaiting payment")))
                .andExpect(content().string(containsString("BDT 2,500")))
                .andExpect(content().string(containsString("Transaction reference")));
        // the technician sees the same timeline but no way to pay
        mvc.perform(get("/jobs/" + job.getId()).session(techS)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Awaiting payment")))
                .andExpect(content().string(not(containsString("Transaction reference"))))
                .andExpect(content().string(not(containsString("Pay securely"))));
    }

    @Test
    void timelineFollowsPaidHeldUntilThenReleaseDue() throws Exception {
        acceptAndPay();
        mvc.perform(get("/jobs/" + job.getId()).session(customerS))
                .andExpect(content().string(containsString("Paid")))
                .andExpect(content().string(containsString("Held until the job is closed")));
        doneAndClosed();
        mvc.perform(get("/jobs/" + job.getId()).session(customerS))
                .andExpect(content().string(containsString("Held until " + Dates.day(payment().getHoldUntil()))))
                .andExpect(content().string(containsString("Report a problem")));
        mvc.perform(get("/jobs/" + job.getId()).session(techS))
                .andExpect(content().string(containsString("Held until " + Dates.day(payment().getHoldUntil()))))
                .andExpect(content().string(not(containsString("Report a problem"))));
    }

    @Test
    void aStrangerNeverSeesThePaymentCard() throws Exception {
        quoteAndAccept();
        mvc.perform(get("/jobs/" + job.getId()).session(strangerS)).andExpect(status().isNotFound());
        // nobody but the payer can send a reference or open a dispute
        mvc.perform(post("/jobs/" + job.getId() + "/payments/" + payment().getId() + "/reference")
                .param("method", "BANK").param("reference", "STRANGER123").session(strangerS))
                .andExpect(flash().attributeExists("toastError"));
        assertFalse(payment().referenceSubmitted());
        mvc.perform(post("/admin/payments/" + payment().getId() + "/confirm").session(customerS)).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/jobs/" + job.getId() + "/payments/" + payment().getId() + "/reference")
                .param("method", "BANK").param("reference", "TECH123456").session(techS)).andExpect(redirectedUrl("/login"));
    }

    @Test
    void adminPagesAreAdminOnly() throws Exception {
        for (String path : List.of("/admin/payments", "/admin/disputes", "/admin/payouts")) {
            mvc.perform(get(path).session(customerS)).andExpect(redirectedUrl("/login"));
            mvc.perform(get(path).session(techS)).andExpect(redirectedUrl("/login"));
            mvc.perform(get(path).session(inspectorS)).andExpect(redirectedUrl("/login"));
            mvc.perform(get(path).session(adminS)).andExpect(status().isOk());
        }
        mvc.perform(get("/inspector").session(adminS)).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/inspector").session(inspectorS)).andExpect(status().isOk())
                .andExpect(content().string(containsString("No inspections assigned")));
    }

    @Test
    void adminSeesTheReferenceAndConfirms() throws Exception {
        quoteAndAccept();
        mvc.perform(get("/admin/payments").session(adminS))
                .andExpect(content().string(containsString("Not sent yet")));
        mvc.perform(post("/jobs/" + job.getId() + "/payments/" + payment().getId() + "/reference")
                .param("method", "BKASH").param("reference", "BK123456789").session(customerS));
        mvc.perform(get("/admin/payments").session(adminS))
                .andExpect(content().string(containsString("BK123456789")))
                .andExpect(content().string(containsString("Confirm received")));
        mvc.perform(post("/admin/payments/" + payment().getId() + "/confirm").session(adminS));
        assertEquals(PaymentState.PAID_HELD, payment().getState());
        mvc.perform(get("/admin/payments").session(adminS)).andExpect(content().string(containsString("Nothing to confirm")));
    }

    @Test
    void badReferenceShowsAShortMessage() throws Exception {
        quoteAndAccept();
        mvc.perform(post("/jobs/" + job.getId() + "/payments/" + payment().getId() + "/reference")
                .param("method", "BKASH").param("reference", "!").session(customerS))
                .andExpect(flash().attributeExists("toastError"));
    }

    @Test
    void disputeWithPhotosInspectionVerdictAndPayoutEndToEnd() throws Exception {
        tech.setPayoutMethod(PayoutMethod.BKASH);
        tech.setPayoutAccount("8801755500042");
        technicians.save(tech);
        acceptAndPay();
        doneAndClosed();

        mvc.perform(multipart("/jobs/" + job.getId() + "/payments/" + payment().getId() + "/dispute")
                        .file(new MockMultipartFile("photos", "leak.png", "image/png", PNG))
                        .param("reason", "Still warm air").session(customerS))
                .andExpect(redirectedUrl("/jobs/" + job.getId()));
        assertEquals(PaymentState.DISPUTED, payment().getState());
        mvc.perform(get("/jobs/" + job.getId()).session(customerS)).andExpect(content().string(containsString("An inspector is deciding")));

        Dispute d = disputeRepo.findFirstByPaymentIdOrderByIdDesc(payment().getId()).orElseThrow();
        Long photoId = photoRepo.findByDisputeIdAndSourceOrderByIdAsc(d.getId(), DisputePhoto.Source.CUSTOMER).get(0).getEvidenceFileId();
        mvc.perform(get("/evidence/" + photoId).session(customerS)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(get("/evidence/" + photoId).session(techS)).andExpect(status().isOk());
        mvc.perform(get("/evidence/" + photoId).session(strangerS)).andExpect(status().isForbidden());

        mvc.perform(get("/admin/disputes").session(adminS))
                .andExpect(content().string(containsString("Still warm air")))
                .andExpect(content().string(containsString("Ina Inspector")));
        mvc.perform(post("/admin/disputes/" + d.getId() + "/assign").param("inspectorId", String.valueOf(inspector.getId())).session(adminS));
        mvc.perform(get("/evidence/" + photoId).session(inspectorS)).andExpect(status().isOk());

        mvc.perform(get("/inspector").session(inspectorS)).andExpect(content().string(containsString("Open checklist")));
        mvc.perform(get("/disputes/" + d.getId() + "/inspection").session(inspectorS))
                .andExpect(content().string(containsString("Manufacturer guideline followed")))
                .andExpect(content().string(containsString("Gauge / pressure reading with temperature")))
                .andExpect(content().string(containsString("Leak test done")))
                .andExpect(content().string(containsString("Electrical safety check")))
                .andExpect(content().string(containsString("8801911100001")));
        mvc.perform(get("/disputes/" + d.getId() + "/inspection").session(strangerS)).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/disputes/" + d.getId() + "/inspection").session(customerS)).andExpect(redirectedUrl("/login"));

        mvc.perform(multipart("/disputes/" + d.getId() + "/inspection")
                        .file(new MockMultipartFile("photos", "gauge.png", "image/png", PNG))
                        .param("answer_guideline", "yes").param("answer_gauge", "yes").param("answer_leak", "yes")
                        .param("answer_electrical", "yes").param("reading_gauge", "60 psi at 27 C")
                        .param("verdict", "TECHNICIAN_RIGHT").param("note", "All fine").session(inspectorS))
                .andExpect(redirectedUrl("/inspector"));
        assertEquals(PaymentState.RELEASE_DUE, payment().getState());
        mvc.perform(get("/disputes/" + d.getId() + "/inspection").session(adminS))
                .andExpect(content().string(containsString("60 psi at 27 C")))
                .andExpect(content().string(containsString("Technician was right")));

        mvc.perform(get("/admin/payouts").session(adminS)).andExpect(status().isOk())
                .andExpect(content().string(containsString("8801755500042")))
                .andExpect(content().string(containsString("BDT 2,250")))
                .andExpect(content().string(containsString("10%")));
        mvc.perform(post("/admin/payments/" + payment().getId() + "/release").param("reference", "TRX-0099887").session(adminS))
                .andExpect(redirectedUrl("/admin/payouts"));
        assertEquals(PaymentState.RELEASED, payment().getState());
        mvc.perform(get("/jobs/" + job.getId()).session(techS)).andExpect(content().string(containsString("Paid to the technician on")));
    }

    @Test
    void incompleteChecklistIsRefusedWithAMessage() throws Exception {
        acceptAndPay();
        doneAndClosed();
        mvc.perform(post("/jobs/" + job.getId() + "/payments/" + payment().getId() + "/dispute").param("reason", "Bad").session(customerS));
        Dispute d = disputeRepo.findFirstByPaymentIdOrderByIdDesc(payment().getId()).orElseThrow();
        mvc.perform(post("/admin/disputes/" + d.getId() + "/assign").param("inspectorId", String.valueOf(inspector.getId())).session(adminS));
        mvc.perform(multipart("/disputes/" + d.getId() + "/inspection").param("verdict", "TECHNICIAN_RIGHT").session(inspectorS))
                .andExpect(flash().attributeExists("toastError"))
                .andExpect(redirectedUrl("/disputes/" + d.getId() + "/inspection"));
        assertEquals(PaymentState.DISPUTED, payment().getState());
    }

    @Test
    void lateDisputeIsRefused() throws Exception {
        acceptAndPay();
        doneAndClosed();
        Payment p = payment();
        p.setHoldUntil(Instant.now().minusSeconds(1));
        payments.save(p);
        mvc.perform(post("/jobs/" + job.getId() + "/payments/" + p.getId() + "/dispute").param("reason", "Late").session(customerS))
                .andExpect(flash().attributeExists("toastError"));
        assertEquals(PaymentState.PAID_HELD, payment().getState());
        mvc.perform(get("/jobs/" + job.getId()).session(customerS)).andExpect(content().string(not(containsString("Report a problem"))));
    }

    @Test
    void payoutDetailsAreWriteOnlyAndMaskedForTheTechnician() throws Exception {
        mvc.perform(get("/technician/profile").session(techS)).andExpect(status().isOk())
                .andExpect(content().string(containsString("No payout details yet")));
        mvc.perform(post("/technician/profile").param("method", "BKASH").param("account", "123").session(techS))
                .andExpect(flash().attributeExists("toastError"));
        mvc.perform(post("/technician/profile").param("method", "BKASH").param("account", "01755500042").session(techS))
                .andExpect(redirectedUrl("/technician/profile"));
        mvc.perform(get("/technician/profile").session(techS))
                .andExpect(content().string(containsString("0042")))
                .andExpect(content().string(not(containsString("8801755500042"))))
                .andExpect(content().string(not(containsString("01755500042"))));
        mvc.perform(post("/technician/profile").param("method", "BANK").param("bankName", "City Bank").param("account", "1234567890").session(techS));
        mvc.perform(get("/technician/profile").session(techS))
                .andExpect(content().string(containsString("7890")))
                .andExpect(content().string(not(containsString("1234567890"))));
        mvc.perform(get("/technician/profile").session(customerS)).andExpect(redirectedUrl("/login"));
        // customers never see payout details anywhere on the job page
        quoteAndAccept();
        mvc.perform(get("/jobs/" + job.getId()).session(customerS)).andExpect(content().string(not(containsString("1234567890"))));
    }

    @Test
    void staffSeeTheirOwnNavigation() throws Exception {
        mvc.perform(get("/admin/payments").session(adminS)).andExpect(content().string(containsString("Payouts due")));
        mvc.perform(get("/inspector").session(inspectorS)).andExpect(content().string(containsString("Inspections")));
        mvc.perform(get("/jobs").session(techS)).andExpect(content().string(containsString("Payout details")));
        mvc.perform(get("/admin").session(adminS)).andExpect(content().string(containsString("Payments to confirm")));
    }
}
