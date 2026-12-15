package com.southpawn.bari360.web;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.rent.RentService;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Landlord rent actions. Logic lives in RentService. */
@Controller
public class RentController {

    private final RentService rent;
    private final CurrentUser currentUser;

    public RentController(RentService rent, CurrentUser currentUser) {
        this.rent = rent;
        this.currentUser = currentUser;
    }

    @PostMapping("/rent/{recordId}/paid")
    public String markPaid(@PathVariable Long recordId, HttpSession s, RedirectAttributes flash) {
        var u = currentUser.get(s, Role.LANDLORD);
        if (u.isEmpty()) return "redirect:/login";
        switch (rent.markPaid(u.get().id(), recordId)) {
            case PAID -> flash.addFlashAttribute("toastOk", "Marked as paid. The tenant got a receipt.");
            case ALREADY_PAID -> flash.addFlashAttribute("toastOk", "That rent was already marked as paid.");
            case NOT_FOUND -> flash.addFlashAttribute("toastError", "We could not find that rent record.");
        }
        return "redirect:/building";
    }

    @PostMapping("/rent/remind/{tenancyId}")
    public String remind(@PathVariable Long tenancyId, HttpSession s, RedirectAttributes flash) {
        var u = currentUser.get(s, Role.LANDLORD);
        if (u.isEmpty()) return "redirect:/login";
        switch (rent.remind(u.get().id(), tenancyId)) {
            case SENT -> flash.addFlashAttribute("toastOk", "Reminder sent.");
            case SMS_FAILED -> flash.addFlashAttribute("toastError", "We could not send the reminder. Try again in a moment.");
            case NOTHING_DUE -> flash.addFlashAttribute("toastOk", "Nothing is due for that tenant.");
            case NOT_FOUND -> flash.addFlashAttribute("toastError", "We could not find that tenant.");
        }
        return "redirect:/building";
    }
}
