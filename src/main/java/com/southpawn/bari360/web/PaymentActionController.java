package com.southpawn.bari360.web;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.payment.DisputeService;
import com.southpawn.bari360.payment.PaymentService;
import com.southpawn.bari360.technician.PayoutMethod;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** What the person who pays can do on a job page: send the bank or bKash reference, or open a dispute. */
@Controller
public class PaymentActionController {

    private final PaymentService payments;
    private final DisputeService disputes;
    private final CurrentUser currentUser;

    public PaymentActionController(PaymentService payments, DisputeService disputes, CurrentUser currentUser) {
        this.payments = payments;
        this.disputes = disputes;
        this.currentUser = currentUser;
    }

    @PostMapping("/jobs/{id}/payments/{paymentId}/reference")
    public String sendReference(@PathVariable Long id, @PathVariable Long paymentId,
                                @RequestParam(required = false) PayoutMethod method,
                                @RequestParam(required = false) String reference, HttpSession s, RedirectAttributes flash) {
        var u = currentUser.get(s, Role.LANDLORD, Role.TENANT);
        if (u.isEmpty()) return "redirect:/login";
        switch (payments.submitReference(u.get().id(), paymentId, method, reference)) {
            case DONE -> flash.addFlashAttribute("toastOk", "Thank you. We will check your payment and text you.");
            case BAD_INPUT -> flash.addFlashAttribute("toastError", "Choose how you paid and enter the transaction reference (4 to 40 letters or numbers).");
            case DUPLICATE -> flash.addFlashAttribute("toastError", "That reference was already used. Check it and try again.");
            default -> flash.addFlashAttribute("toastError", "That payment cannot take a reference now.");
        }
        return "redirect:/jobs/" + id;
    }

    @PostMapping("/jobs/{id}/payments/{paymentId}/dispute")
    public String dispute(@PathVariable Long id, @PathVariable Long paymentId,
                          @RequestParam(required = false) String reason,
                          @RequestParam(name = "photos", required = false) List<MultipartFile> photos,
                          HttpSession s, RedirectAttributes flash) {
        var u = currentUser.get(s, Role.LANDLORD, Role.TENANT);
        if (u.isEmpty()) return "redirect:/login";
        try {
            switch (disputes.open(u.get().id(), paymentId, reason, photos)) {
                case DONE -> flash.addFlashAttribute("toastOk", "Dispute opened. The payment stays on hold and we will text you.");
                case BAD_INPUT -> flash.addFlashAttribute("toastError", "Tell us what is wrong, in up to 1000 characters.");
                default -> flash.addFlashAttribute("toastError", "The 3-day dispute window for this payment is over, or it cannot be disputed.");
            }
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("toastError", e.getMessage());
        }
        return "redirect:/jobs/" + id;
    }
}
