package com.southpawn.bari360.web;

import com.southpawn.bari360.technician.TechnicianOnboardingService;
import com.southpawn.bari360.technician.TechnicianViews;
import com.southpawn.bari360.auth.Role;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class TechnicianOnboardingController {
    private static final String LOGIN = "redirect:/login?role=technician&next=/technicians/apply";

    /** Tenants and landlords cannot apply: they get a page that says so and offers to switch accounts. */
    private static String notTechnician(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        return "technicians/needs-technician";
    }

    private final TechnicianOnboardingService onboarding;
    private final CurrentUser currentUser;

    public TechnicianOnboardingController(TechnicianOnboardingService onboarding, CurrentUser currentUser) {
        this.onboarding = onboarding;
        this.currentUser = currentUser;
    }

    @GetMapping("/technicians/apply")
    public String form(HttpSession session, Model model, HttpServletResponse response) {
        var u = currentUser.get(session);
        if (u.isEmpty()) return LOGIN;
        if (u.get().role() != Role.TECHNICIAN) return notTechnician(response);
        model.addAttribute("trades", TechnicianViews.TRADES);
        onboarding.findByUserId(u.get().id()).ifPresent(tech -> {
            model.addAttribute("techApp", tech);
            model.addAttribute("references", onboarding.referencesFor(tech.getId()));
        });
        return "technicians/apply";
    }

    @PostMapping("/technicians/apply")
    public String submit(
            @RequestParam(name = "trades", required = false) List<String> trades,
            @RequestParam(required = false) String area,
            @RequestParam(required = false) String nidNumber,
            @RequestParam(required = false) MultipartFile nidPhoto,
            @RequestParam(required = false) MultipartFile selfiePhoto,
            @RequestParam(required = false) MultipartFile certificatePhoto,
            @RequestParam(required = false) String ref1Name,
            @RequestParam(required = false) String ref1Phone,
            @RequestParam(required = false) String ref2Name,
            @RequestParam(required = false) String ref2Phone,
            HttpSession session,
            Model model,
            RedirectAttributes flash,
            HttpServletResponse response) {
        var u = currentUser.get(session);
        if (u.isEmpty()) return LOGIN;
        if (u.get().role() != Role.TECHNICIAN) return notTechnician(response);
        try {
            onboarding.apply(u.get().id(), new TechnicianOnboardingService.ApplyCommand(
                    trades, area, nidNumber, nidPhoto, selfiePhoto, certificatePhoto,
                    ref1Name, ref1Phone, ref2Name, ref2Phone));
            flash.addFlashAttribute("toastOk", "Application submitted. We texted your two references to confirm.");
            return "redirect:/technicians/apply";
        } catch (IllegalArgumentException | IllegalStateException ex) {
            model.addAttribute("error", ex.getMessage());
            model.addAttribute("trades", TechnicianViews.TRADES);
            model.addAttribute("selectedTrades", trades == null ? List.of() : trades);
            model.addAttribute("area", area);
            model.addAttribute("nidNumber", nidNumber);
            model.addAttribute("ref1Name", ref1Name);
            model.addAttribute("ref1Phone", ref1Phone);
            model.addAttribute("ref2Name", ref2Name);
            model.addAttribute("ref2Phone", ref2Phone);
            onboarding.findByUserId(u.get().id()).ifPresent(tech -> {
                model.addAttribute("techApp", tech);
                model.addAttribute("references", onboarding.referencesFor(tech.getId()));
            });
            return "technicians/apply";
        }
    }
}
