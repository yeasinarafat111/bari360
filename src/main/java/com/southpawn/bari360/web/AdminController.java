package com.southpawn.bari360.web;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.technician.*;
import jakarta.servlet.http.HttpSession;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Admin and Inspector area (/admin) with document review, skill tests, verification, and training records. */
@Controller
@RequestMapping("/admin")
public class AdminController {
    private final TechnicianService technicianService;
    private final TechnicianOnboardingService onboarding;
    private final TechnicianRepository technicians;
    private final UserRepository users;
    private final CurrentUser currentUser;

    public AdminController(TechnicianService technicianService,
                           TechnicianOnboardingService onboarding,
                           TechnicianRepository technicians,
                           UserRepository users,
                           CurrentUser currentUser) {
        this.technicianService = technicianService;
        this.onboarding = onboarding;
        this.technicians = technicians;
        this.users = users;
        this.currentUser = currentUser;
    }

    @GetMapping
    public String overview(HttpSession s, Model model) {
        if (requireStaff(s) == null) return "redirect:/login";
        List<TechnicianViews.TechnicianCard> all = technicianService.listForAdmin(null);
        long pendingCount = all.stream().filter(t -> t.status() == VerificationStatus.APPLIED
                || t.status() == VerificationStatus.DOCS_CHECKED
                || t.status() == VerificationStatus.SKILL_TEST_PASSED).count();
        long verifiedCount = all.stream().filter(TechnicianViews.TechnicianCard::verified).count();
        List<TechnicianViews.TechnicianCard> underReview = all.stream()
                .filter(TechnicianViews.TechnicianCard::underReview).toList();
        model.addAttribute("pendingCount", pendingCount);
        model.addAttribute("verifiedCount", verifiedCount);
        model.addAttribute("underReviewCount", underReview.size());
        model.addAttribute("underReview", underReview);
        model.addAttribute("pendingList", all.stream().filter(t -> !t.verified() && t.status() != VerificationStatus.REJECTED).toList());
        return "admin/index";
    }

    @GetMapping("/technicians")
    public String list(@RequestParam(required = false) VerificationStatus status, HttpSession s, Model model) {
        if (requireStaff(s) == null) return "redirect:/login";
        model.addAttribute("technicians", technicianService.listForAdmin(status));
        model.addAttribute("statuses", VerificationStatus.values());
        model.addAttribute("selectedStatus", status);
        return "admin/technicians";
    }

    @GetMapping("/technicians/{id}")
    public String detail(@PathVariable Long id, HttpSession s, Model model) {
        SessionUser staff = requireStaff(s);
        if (staff == null) return "redirect:/login";
        Technician tech = technicians.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        User applicant = users.findById(tech.getUserId()).orElse(null);
        User inspectorUser = users.findById(staff.id()).orElse(null);

        model.addAttribute("tech", tech);
        model.addAttribute("applicant", applicant);
        model.addAttribute("underReview", TrustScoreCalculator.isUnderReview(tech));
        model.addAttribute("isNew", TrustScoreCalculator.isNewTechnician(tech.getCompletedJobs()));
        model.addAttribute("references", onboarding.referencesFor(id));
        model.addAttribute("skillTests", onboarding.skillTestsFor(id));
        model.addAttribute("trainings", onboarding.trainingsFor(id));
        model.addAttribute("trades", TechnicianViews.TRADES);
        model.addAttribute("today", LocalDate.now());
        model.addAttribute("defaultInspector", inspectorUser != null && inspectorUser.getName() != null
                ? inspectorUser.getName() : staff.role().name());
        return "admin/technician-detail";
    }

    @PostMapping("/technicians/{id}/docs-checked")
    public String docsChecked(@PathVariable Long id, HttpSession s, RedirectAttributes flash) {
        if (requireStaff(s) == null) return "redirect:/login";
        try {
            onboarding.markDocsChecked(id);
            flash.addFlashAttribute("toastOk", "Documents marked as checked.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            flash.addFlashAttribute("toastError", ex.getMessage());
        }
        return "redirect:/admin/technicians/" + id;
    }

    @PostMapping("/technicians/{id}/skill-test")
    public String recordSkillTest(@PathVariable Long id,
                                  @RequestParam LocalDate testDate,
                                  @RequestParam String inspectorName,
                                  @RequestParam String trade,
                                  @RequestParam int score,
                                  @RequestParam(defaultValue = "false") boolean passed,
                                  @RequestParam(required = false) String notes,
                                  HttpSession s, RedirectAttributes flash) {
        SessionUser staff = requireStaff(s);
        if (staff == null) return "redirect:/login";
        try {
            onboarding.recordSkillTest(id, testDate, staff.id(), inspectorName, trade, score, notes, passed);
            flash.addFlashAttribute("toastOk", passed ? "Skill test passed and recorded." : "Skill test recorded.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            flash.addFlashAttribute("toastError", ex.getMessage());
        }
        return "redirect:/admin/technicians/" + id;
    }

    @PostMapping("/technicians/{id}/verify")
    public String verify(@PathVariable Long id, HttpSession s, RedirectAttributes flash) {
        if (requireStaff(s) == null) return "redirect:/login";
        try {
            onboarding.verify(id);
            flash.addFlashAttribute("toastOk", "Technician verified and listed in the directory.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            flash.addFlashAttribute("toastError", ex.getMessage());
        }
        return "redirect:/admin/technicians/" + id;
    }

    @PostMapping("/technicians/{id}/reject")
    public String reject(@PathVariable Long id, @RequestParam(required = false) String reason,
                         HttpSession s, RedirectAttributes flash) {
        if (requireStaff(s) == null) return "redirect:/login";
        try {
            onboarding.reject(id, reason);
            flash.addFlashAttribute("toastOk", "Application rejected.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            flash.addFlashAttribute("toastError", ex.getMessage());
        }
        return "redirect:/admin/technicians/" + id;
    }

    @PostMapping("/technicians/{id}/training")
    public String addTraining(@PathVariable Long id,
                              @RequestParam LocalDate trainingDate,
                              @RequestParam String topic,
                              @RequestParam String inspectorName,
                              @RequestParam(required = false) String notes,
                              HttpSession s, RedirectAttributes flash) {
        SessionUser staff = requireStaff(s);
        if (staff == null) return "redirect:/login";
        try {
            onboarding.addTraining(id, trainingDate, topic, staff.id(), inspectorName, notes);
            flash.addFlashAttribute("toastOk", "Training record added.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            flash.addFlashAttribute("toastError", ex.getMessage());
        }
        return "redirect:/admin/technicians/" + id;
    }

    /** Returns staff user if ADMIN or INSPECTOR; null if not logged in; throws 403 for other roles. */
    private SessionUser requireStaff(HttpSession s) {
        var u = currentUser.get(s);
        if (u.isEmpty()) return null;
        Role role = u.get().role();
        if (role != Role.ADMIN && role != Role.INSPECTOR) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return u.get();
    }
}
