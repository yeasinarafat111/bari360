package com.southpawn.bari360.web;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.rent.RentService;
import com.southpawn.bari360.auth.SessionUser;
import com.southpawn.bari360.tenancy.*;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.util.Optional;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class TenancyController {
    private final TenancyService service;
    private final CurrentUser currentUser;
    private final RentService rent;

    public TenancyController(TenancyService service, CurrentUser currentUser, RentService rent) {
        this.rent = rent;
        this.service = service;
        this.currentUser = currentUser;
    }

    private Optional<SessionUser> tenant(HttpSession s) {
        return currentUser.get(s, Role.TENANT);
    }

    private Optional<SessionUser> landlord(HttpSession s) {
        return currentUser.get(s, Role.LANDLORD);
    }

    @GetMapping("/tenancy/find")
    public String find(@RequestParam(required = false) String q, HttpSession s, Model model) {
        if (tenant(s).isEmpty()) return "redirect:/login";
        if (q != null) {
            model.addAttribute("q", q);
            model.addAttribute("matches", service.search(q));
            if (q.isBlank()) model.addAttribute("errors", java.util.Map.of("q", "Enter a Bari Code, phone number or email"));
        }
        return "tenancy/find";
    }

    @PostMapping("/tenancy/request")
    public String request(@Valid RequestForm form, BindingResult result, HttpSession s, RedirectAttributes flash) {
        var u = tenant(s);
        if (u.isEmpty()) return "redirect:/login";
        if (result.hasErrors()) {
            flash.addFlashAttribute("toastError", "Choose a flat to request.");
            return "redirect:/tenancy/find";
        }
        switch (service.requestFlat(u.get().id(), form.flatId())) {
            case SENT -> flash.addFlashAttribute("toastOk", "Request sent. The landlord will review it.");
            case NO_SUCH_FLAT -> flash.addFlashAttribute("toastError", "That flat no longer exists.");
            case FLAT_TAKEN -> flash.addFlashAttribute("toastError", "That flat already has a request or a tenant.");
            case ALREADY_HAS_TENANCY -> flash.addFlashAttribute("toastError", "You already have an active request or home.");
        }
        return "redirect:/me";
    }

    @GetMapping("/tenancy/requests")
    public String requests(HttpSession s, Model model) {
        var u = landlord(s);
        if (u.isEmpty()) return "redirect:/login";
        model.addAttribute("summary", service.requestsFor(u.get().id()));
        return "tenancy/requests";
    }

    @PostMapping("/tenancy/{id}/approve")
    public String approve(@PathVariable Long id, HttpSession s, RedirectAttributes flash) {
        return decide(id, true, s, flash);
    }

    @PostMapping("/tenancy/{id}/reject")
    public String reject(@PathVariable Long id, HttpSession s, RedirectAttributes flash) {
        return decide(id, false, s, flash);
    }

    private String decide(Long id, boolean approve, HttpSession s, RedirectAttributes flash) {
        var u = landlord(s);
        if (u.isEmpty()) return "redirect:/login";
        switch (service.decide(u.get().id(), id, approve)) {
            case APPROVED -> flash.addFlashAttribute("toastOk", "Request approved.");
            case REJECTED -> flash.addFlashAttribute("toastOk", "Request rejected.");
            case FLAT_TAKEN -> flash.addFlashAttribute("toastError", "This flat already has an approved tenant.");
            case NOT_PENDING -> flash.addFlashAttribute("toastError", "This request was already handled.");
            case NOT_FOUND -> flash.addFlashAttribute("toastError", "Request not found.");
        }
        return "redirect:/tenancy/requests";
    }

    @GetMapping("/me")
    public String me(HttpSession s, Model model) {
        var u = currentUser.get(s);
        if (u.isEmpty()) return "redirect:/login";
        if (u.get().role() == Role.LANDLORD) return "redirect:/building";
        if (u.get().role() != Role.TENANT) return "redirect:/jobs";
        model.addAttribute("home", service.homeFor(u.get().id()).orElse(null));
        model.addAttribute("rents", rent.historyFor(u.get().id()));
        return "tenancy/me";
    }
}
