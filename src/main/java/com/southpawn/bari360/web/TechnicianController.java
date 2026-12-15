package com.southpawn.bari360.web;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.technician.BookForm;
import com.southpawn.bari360.technician.TechnicianService;
import com.southpawn.bari360.technician.TechnicianViews;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

@Controller
public class TechnicianController {
    private final TechnicianService service;
    private final CurrentUser currentUser;

    public TechnicianController(TechnicianService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    /** Public directory. */
    @GetMapping("/technicians")
    public String list(@RequestParam(required = false) String trade, @RequestParam(required = false) String area,
                       Model model) {
        model.addAttribute("technicians", service.search(trade, area));
        model.addAttribute("trades", TechnicianViews.TRADES);
        model.addAttribute("areas", service.areas());
        model.addAttribute("trade", trade);
        model.addAttribute("area", area);
        return "technicians";
    }

    @GetMapping("/technicians/{id}/book")
    public String bookForm(@PathVariable Long id, HttpSession s, Model model) {
        if (currentUser.get(s, Role.LANDLORD, Role.TENANT).isEmpty()) return "redirect:/login";
        return service.find(id).map(t -> {
            model.addAttribute("technician", t);
            return "technicians/book";
        }).orElse("redirect:/technicians");
    }

    @PostMapping("/technicians/{id}/book")
    public String book(@PathVariable Long id, @Valid BookForm form, BindingResult result, HttpSession s, Model model) {
        var u = currentUser.get(s, Role.LANDLORD, Role.TENANT);
        if (u.isEmpty()) return "redirect:/login";
        var tech = service.find(id);
        if (tech.isEmpty()) return "redirect:/technicians";
        model.addAttribute("technician", tech.get());
        if (result.hasErrors()) {
            model.addAttribute("errors", FormErrors.of(result));
            model.addAttribute("description", form.description());
            return "technicians/book";
        }
        service.book(u.get().id(), id, form.description());
        model.addAttribute("description", form.description().trim());
        return "technicians/booked";
    }

    @GetMapping("/jobs")
    public String jobs(HttpSession s, Model model) {
        var u = currentUser.get(s);
        if (u.isEmpty()) return "redirect:/login";
        model.addAttribute("jobs", service.jobsFor(u.get()));
        model.addAttribute("asTechnician", u.get().role() == Role.TECHNICIAN);
        return "jobs";
    }
}
