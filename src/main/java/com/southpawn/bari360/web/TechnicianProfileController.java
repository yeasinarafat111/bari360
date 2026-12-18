package com.southpawn.bari360.web;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.technician.PayoutMethod;
import com.southpawn.bari360.technician.TechnicianProfileService;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** A technician's payout details. The number is write-only here: after saving, only the last 4 characters show. */
@Controller
public class TechnicianProfileController {

    private final TechnicianProfileService profile;
    private final CurrentUser currentUser;

    public TechnicianProfileController(TechnicianProfileService profile, CurrentUser currentUser) {
        this.profile = profile;
        this.currentUser = currentUser;
    }

    @GetMapping("/technician/profile")
    public String show(HttpSession s, Model model) {
        var u = currentUser.get(s, Role.TECHNICIAN);
        if (u.isEmpty()) return "redirect:/login";
        var view = profile.view(u.get().id());
        if (view.isEmpty()) return "redirect:/jobs";
        model.addAttribute("profile", view.get());
        return "technicians/profile";
    }

    @PostMapping("/technician/profile")
    public String save(@RequestParam(required = false) PayoutMethod method, @RequestParam(required = false) String bankName,
                       @RequestParam(required = false) String account, HttpSession s, RedirectAttributes flash) {
        var u = currentUser.get(s, Role.TECHNICIAN);
        if (u.isEmpty()) return "redirect:/login";
        switch (profile.savePayout(u.get().id(), method, bankName, account)) {
            case SAVED -> flash.addFlashAttribute("toastOk", "Payout details saved.");
            case BAD_INPUT -> flash.addFlashAttribute("toastError", "Check the details: a bank needs a bank name and 6 to 20 digits, bKash needs a mobile number like 01XXXXXXXXX.");
            case NOT_FOUND -> flash.addFlashAttribute("toastError", "We could not find your technician profile.");
        }
        return "redirect:/technician/profile";
    }
}
