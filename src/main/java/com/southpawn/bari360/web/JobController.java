package com.southpawn.bari360.web;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.payment.PaymentCardService;
import com.southpawn.bari360.technician.*;
import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class JobController {
    private final TechnicianService technicianService;
    private final JobWorkflowService workflow;
    private final TechnicianRepository technicians;
    private final UserRepository users;
    private final CurrentUser currentUser;
    private final PaymentCardService paymentCards;

    public JobController(TechnicianService technicianService, JobWorkflowService workflow,
                         TechnicianRepository technicians, UserRepository users, CurrentUser currentUser,
                         PaymentCardService paymentCards) {
        this.paymentCards = paymentCards;
        this.technicianService = technicianService;
        this.workflow = workflow;
        this.technicians = technicians;
        this.users = users;
        this.currentUser = currentUser;
    }

    @GetMapping("/jobs")
    public String jobs(HttpSession s, Model model) {
        var u = currentUser.get(s);
        if (u.isEmpty()) return "redirect:/login";
        model.addAttribute("jobs", technicianService.jobsFor(u.get()));
        model.addAttribute("asTechnician", u.get().role() == Role.TECHNICIAN);
        return "jobs";
    }

    @GetMapping("/jobs/{id}")
    public String detail(@PathVariable Long id, HttpSession s, Model model) {
        var uOpt = currentUser.get(s);
        if (uOpt.isEmpty()) return "redirect:/login";
        SessionUser u = uOpt.get();
        Job job = workflow.findForParty(u, id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        Technician tech = technicians.findById(job.getTechnicianId()).orElse(null);
        User techUser = tech != null ? users.findById(tech.getUserId()).orElse(null) : null;
        User requester = users.findById(job.getRequesterId()).orElse(null);
        User landlord = job.getLandlordId() != null ? users.findById(job.getLandlordId()).orElse(null) : null;

        boolean isTech = tech != null && u.id().equals(tech.getUserId());
        boolean isRequester = u.id().equals(job.getRequesterId());
        boolean isLandlord = job.getLandlordId() != null && u.id().equals(job.getLandlordId());
        boolean isCustomerActor = isRequester || (isLandlord && job.getLandlordApproval() == LandlordApproval.LANDLORD_PAYS);
        boolean isExtraWorkApprover = u.id().equals(job.extraWorkApproverId());

        List<EvidenceFile> evidence = workflow.evidenceForJob(job.getId());
        List<ExtraWorkRequest> extraWorks = workflow.extraWorkForJob(job.getId());

        model.addAttribute("job", job);
        model.addAttribute("technician", tech);
        model.addAttribute("techName", techUser != null && techUser.getName() != null ? techUser.getName() : "Technician");
        model.addAttribute("requesterName", requester != null && requester.getName() != null ? requester.getName() : "Customer");
        model.addAttribute("landlordName", landlord != null && landlord.getName() != null ? landlord.getName() : null);
        model.addAttribute("isTech", isTech);
        model.addAttribute("isLandlord", isLandlord);
        model.addAttribute("isCustomerActor", isCustomerActor);
        model.addAttribute("isExtraWorkApprover", isExtraWorkApprover);
        model.addAttribute("rateCard", tech != null ? RateCard.forTrade(tech.getTrade()) : List.of());
        model.addAttribute("beforePhotos", evidence.stream().filter(e -> e.getKind() == EvidenceKind.BEFORE).toList());
        model.addAttribute("afterPhotos", evidence.stream().filter(e -> e.getKind() == EvidenceKind.AFTER).toList());
        model.addAttribute("extraWorks", extraWorks);
        model.addAttribute("extraPhotos", evidence.stream()
                .filter(e -> e.getKind() == EvidenceKind.EXTRA_WORK || e.getKind() == EvidenceKind.AC_GAUGE).toList());
        model.addAttribute("canCancel", JobStateMachine.canTransition(job.getStatus(), JobStatus.CANCELLED));
        model.addAttribute("isAcJob", tech != null && tech.offersTrade("AC"));
        model.addAttribute("paymentCards", paymentCards.cardsFor(job, u.id()));
        model.addAttribute("payPrimary", job.getStatus() == JobStatus.ACCEPTED);
        return "jobs/detail";
    }

    @PostMapping("/jobs/{id}/landlord-decision")
    public String landlordDecision(@PathVariable Long id, @RequestParam LandlordApproval decision,
                                   HttpSession s, RedirectAttributes flash) {
        return runAction(s, id, flash, u -> {
            workflow.landlordDecide(u.id(), id, decision);
            flash.addFlashAttribute("toastOk", "Repair request updated.");
        });
    }

    @PostMapping("/jobs/{id}/quote")
    public String quote(@PathVariable Long id,
                        @RequestParam(required = false) String rateCardCode,
                        @RequestParam(required = false) BigDecimal price,
                        HttpSession s, RedirectAttributes flash) {
        return runAction(s, id, flash, u -> {
            workflow.quote(u.id(), id, rateCardCode, price);
            flash.addFlashAttribute("toastOk", "Quote sent to the customer.");
        });
    }

    @PostMapping("/jobs/{id}/accept")
    public String accept(@PathVariable Long id, HttpSession s, RedirectAttributes flash) {
        return runAction(s, id, flash, u -> {
            workflow.acceptQuote(u.id(), id);
            flash.addFlashAttribute("toastOk", "Quote accepted. Check your SMS for the 4-digit start code.");
        });
    }

    @PostMapping("/jobs/{id}/start")
    public String start(@PathVariable Long id,
                        @RequestParam(required = false) String startCode,
                        @RequestParam(required = false) List<MultipartFile> beforePhotos,
                        HttpSession s, RedirectAttributes flash) {
        return runAction(s, id, flash, u -> {
            workflow.startJob(u.id(), id, startCode, beforePhotos);
            flash.addFlashAttribute("toastOk", "Job started. Finish code texted to customer.");
        });
    }

    @PostMapping("/jobs/{id}/complete")
    public String complete(@PathVariable Long id,
                           @RequestParam(required = false) String finishCode,
                           @RequestParam(required = false) List<MultipartFile> beforePhotos,
                           @RequestParam(required = false) List<MultipartFile> afterPhotos,
                           HttpSession s, RedirectAttributes flash) {
        return runAction(s, id, flash, u -> {
            workflow.completeJob(u.id(), id, finishCode, beforePhotos, afterPhotos);
            flash.addFlashAttribute("toastOk", "Job marked completed.");
        });
    }

    @PostMapping("/jobs/{id}/close")
    public String close(@PathVariable Long id, HttpSession s, RedirectAttributes flash) {
        return runAction(s, id, flash, u -> {
            workflow.closeJob(u.id(), id);
            flash.addFlashAttribute("toastOk", "Job closed. Please leave a rating below.");
        });
    }

    @PostMapping("/jobs/{id}/cancel")
    public String cancel(@PathVariable Long id, HttpSession s, RedirectAttributes flash) {
        return runAction(s, id, flash, u -> {
            workflow.cancelJob(u, id);
            flash.addFlashAttribute("toastOk", "Job cancelled.");
        });
    }

    @PostMapping("/jobs/{id}/extra-work")
    public String raiseExtraWork(@PathVariable Long id,
                                 @RequestParam(required = false) String reason,
                                 @RequestParam(required = false) BigDecimal price,
                                 @RequestParam(defaultValue = "false") boolean acGasRefill,
                                 @RequestParam(required = false) BigDecimal roomTemperature,
                                 @RequestParam(required = false) MultipartFile gaugePhoto,
                                 @RequestParam(required = false) List<MultipartFile> photos,
                                 HttpSession s, RedirectAttributes flash) {
        return runAction(s, id, flash, u -> {
            workflow.raiseExtraWork(u.id(), id, reason, price, acGasRefill, roomTemperature, gaugePhoto, photos);
            flash.addFlashAttribute("toastOk", "Extra work request sent for approval.");
        });
    }

    @PostMapping("/jobs/{id}/extra-work/{extraId}/decide")
    public String decideExtraWork(@PathVariable Long id, @PathVariable Long extraId,
                                  @RequestParam boolean approve,
                                  HttpSession s, RedirectAttributes flash) {
        return runAction(s, id, flash, u -> {
            workflow.decideExtraWork(u.id(), extraId, approve);
            flash.addFlashAttribute("toastOk", approve ? "Extra work approved." : "Extra work rejected.");
        });
    }

    @PostMapping("/jobs/{id}/rate")
    public String rate(@PathVariable Long id, @RequestParam int stars,
                       @RequestParam(required = false) String comment,
                       HttpSession s, RedirectAttributes flash) {
        return runAction(s, id, flash, u -> {
            workflow.rateJob(u.id(), id, stars, comment);
            flash.addFlashAttribute("toastOk", "Rating saved. Thank you!");
        });
    }

    private String runAction(HttpSession s, Long jobId, RedirectAttributes flash,
                             java.util.function.Consumer<SessionUser> action) {
        var u = currentUser.get(s);
        if (u.isEmpty()) return "redirect:/login";
        try {
            action.accept(u.get());
        } catch (IllegalArgumentException | IllegalStateException ex) {
            flash.addFlashAttribute("toastError", ex.getMessage());
        }
        return "redirect:/jobs/" + jobId;
    }
}
