package com.southpawn.bari360.web;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.payment.*;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Admin only: confirm received payments, assign inspectors, record payouts and refunds. */
@Controller
@RequestMapping("/admin")
public class AdminPaymentController {

    private final PaymentService payments;
    private final DisputeService disputes;
    private final CurrentUser currentUser;

    public AdminPaymentController(PaymentService payments, DisputeService disputes, CurrentUser currentUser) {
        this.payments = payments;
        this.disputes = disputes;
        this.currentUser = currentUser;
    }

    @GetMapping("/payments")
    public String toConfirm(HttpSession s, Model model) {
        if (currentUser.get(s, Role.ADMIN).isEmpty()) return "redirect:/login";
        model.addAttribute("rows", payments.toConfirm());
        return "admin/payments";
    }

    @PostMapping("/payments/{id}/confirm")
    public String confirm(@PathVariable Long id, HttpSession s, RedirectAttributes flash) {
        var u = currentUser.get(s, Role.ADMIN);
        if (u.isEmpty()) return "redirect:/login";
        switch (payments.confirm(Actor.of(u.get()), id)) {
            case DONE -> flash.addFlashAttribute("toastOk", "Payment confirmed and held. The customer and technician got a text.");
            case BAD_INPUT -> flash.addFlashAttribute("toastError", "The customer has not sent a reference yet.");
            default -> flash.addFlashAttribute("toastError", "That payment cannot be confirmed now.");
        }
        return "redirect:/admin/payments";
    }

    @PostMapping("/payments/{id}/reject")
    public String reject(@PathVariable Long id, HttpSession s, RedirectAttributes flash) {
        var u = currentUser.get(s, Role.ADMIN);
        if (u.isEmpty()) return "redirect:/login";
        if (payments.rejectReference(Actor.of(u.get()), id) == PaymentService.Outcome.DONE) {
            flash.addFlashAttribute("toastOk", "Reference rejected. The customer was asked to send it again.");
        } else {
            flash.addFlashAttribute("toastError", "That payment has no reference to reject.");
        }
        return "redirect:/admin/payments";
    }

    @GetMapping("/disputes")
    public String disputeList(HttpSession s, Model model) {
        if (currentUser.get(s, Role.ADMIN).isEmpty()) return "redirect:/login";
        model.addAttribute("rows", disputes.openDisputes());
        model.addAttribute("inspectors", disputes.inspectors());
        return "admin/disputes";
    }

    @PostMapping("/disputes/{id}/assign")
    public String assign(@PathVariable Long id, @RequestParam(required = false) Long inspectorId, HttpSession s,
                         RedirectAttributes flash) {
        var u = currentUser.get(s, Role.ADMIN);
        if (u.isEmpty()) return "redirect:/login";
        switch (disputes.assign(Actor.of(u.get()), id, inspectorId)) {
            case DONE -> flash.addFlashAttribute("toastOk", "Inspector assigned. Everyone got a text.");
            case BAD_INPUT -> flash.addFlashAttribute("toastError", "Choose an inspector from the list.");
            default -> flash.addFlashAttribute("toastError", "That dispute cannot be assigned now.");
        }
        return "redirect:/admin/disputes";
    }

    @GetMapping("/payouts")
    public String payouts(HttpSession s, Model model) {
        if (currentUser.get(s, Role.ADMIN).isEmpty()) return "redirect:/login";
        model.addAttribute("payouts", payments.payoutsDue());
        model.addAttribute("refunds", payments.refundsDue());
        return "admin/payouts";
    }

    @PostMapping("/payments/{id}/release")
    public String release(@PathVariable Long id, @RequestParam(required = false) String reference, HttpSession s,
                          RedirectAttributes flash) {
        var u = currentUser.get(s, Role.ADMIN);
        if (u.isEmpty()) return "redirect:/login";
        switch (payments.recordPayout(Actor.of(u.get()), id, reference)) {
            case DONE -> flash.addFlashAttribute("toastOk", "Payout recorded. The technician got a text.");
            case BAD_INPUT -> flash.addFlashAttribute("toastError", "Enter the transfer reference (4 to 40 letters or numbers).");
            case NO_PAYOUT_DETAILS -> flash.addFlashAttribute("toastError", "This technician has not added bank or bKash details yet.");
            default -> flash.addFlashAttribute("toastError", "That payment is not ready to pay out.");
        }
        return "redirect:/admin/payouts";
    }

    @PostMapping("/payments/{id}/refund")
    public String refund(@PathVariable Long id, @RequestParam(required = false) String reference, HttpSession s,
                         RedirectAttributes flash) {
        var u = currentUser.get(s, Role.ADMIN);
        if (u.isEmpty()) return "redirect:/login";
        switch (payments.recordRefund(Actor.of(u.get()), id, reference)) {
            case DONE -> flash.addFlashAttribute("toastOk", "Refund recorded. The customer got a text.");
            case BAD_INPUT -> flash.addFlashAttribute("toastError", "Enter the transfer reference (4 to 40 letters or numbers).");
            default -> flash.addFlashAttribute("toastError", "That refund is not waiting to be sent.");
        }
        return "redirect:/admin/payouts";
    }
}
