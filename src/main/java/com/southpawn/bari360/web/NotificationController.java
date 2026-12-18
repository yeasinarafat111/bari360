package com.southpawn.bari360.web;

import com.southpawn.bari360.applink.AlertsService;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.notify.NotificationService;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** /notifications (the bell) and the optional "Get free SMS alerts" step for tenants and technicians. */
@Controller
public class NotificationController {
    private final NotificationService notifications;
    private final AlertsService alerts;
    private final CurrentUser currentUser;

    public NotificationController(NotificationService notifications, AlertsService alerts, CurrentUser currentUser) {
        this.notifications = notifications;
        this.alerts = alerts;
        this.currentUser = currentUser;
    }

    @GetMapping("/notifications")
    public String list(HttpSession s, Model model) {
        var u = currentUser.get(s);
        if (u.isEmpty()) return "redirect:/login";
        model.addAttribute("items", notifications.latest(u.get().id()).stream().map(NotificationController::view).toList());
        boolean offer = alerts.enabled() && u.get().role() != Role.LANDLORD && !alerts.isOn(u.get().id());
        model.addAttribute("offerAlerts", offer);
        model.addAttribute("alertsConsentText", AlertsService.CONSENT_TEXT);
        return "notifications/index";
    }

    public record NotificationView(Long id, String text, String link, boolean readFlag, String when) {}

    private static final java.time.format.DateTimeFormatter WHEN =
            java.time.format.DateTimeFormatter.ofPattern("d MMM, HH:mm").withZone(java.time.ZoneId.of("Asia/Dhaka"));

    private static NotificationView view(com.southpawn.bari360.notify.Notification n) {
        String link = n.getLink() != null && n.getLink().startsWith("/") && !n.getLink().startsWith("//") ? n.getLink() : null;
        return new NotificationView(n.getId(), n.getText(), link, n.isReadFlag(), WHEN.format(n.getCreatedAt()));
    }

    @PostMapping("/notifications/{id}/read")
    public String read(@PathVariable Long id, HttpSession s) {
        var u = currentUser.get(s);
        if (u.isEmpty()) return "redirect:/login";
        notifications.markRead(u.get().id(), id);
        return "redirect:/notifications";
    }

    @PostMapping("/notifications/read-all")
    public String readAll(HttpSession s) {
        var u = currentUser.get(s);
        if (u.isEmpty()) return "redirect:/login";
        notifications.markAllRead(u.get().id());
        return "redirect:/notifications";
    }

    @PostMapping("/alerts/start")
    public String startAlerts(@RequestParam(defaultValue = "false") boolean consent, HttpSession s, RedirectAttributes flash) {
        var u = currentUser.get(s);
        if (u.isEmpty()) return "redirect:/login";
        switch (alerts.start(u.get().id(), u.get().phone(), consent)) {
            case OTP_SENT -> { flash.addFlashAttribute("toastOk", "We sent a code to your phone."); flash.addFlashAttribute("alertsCodeStep", true); }
            case ALREADY_ON -> flash.addFlashAttribute("toastOk", "Free SMS alerts are already on.");
            case TOO_SOON -> flash.addFlashAttribute("toastError", "Please wait a minute before asking for another code.");
            case CONSENT_REQUIRED -> flash.addFlashAttribute("toastError", "Tick the box to agree, then try again.");
            case FAILED -> flash.addFlashAttribute("toastError", "We could not send the code. Please try again.");
            case DISABLED -> flash.addFlashAttribute("toastError", "Free SMS alerts are not available yet.");
        }
        return "redirect:/notifications";
    }

    @PostMapping("/alerts/verify")
    public String verifyAlerts(@RequestParam String otp, HttpSession s, RedirectAttributes flash) {
        var u = currentUser.get(s);
        if (u.isEmpty()) return "redirect:/login";
        switch (alerts.verify(u.get().id(), u.get().phone(), otp.trim())) {
            case ACTIVATED -> flash.addFlashAttribute("toastOk", "Free SMS alerts are on.");
            case WRONG_OTP -> { flash.addFlashAttribute("toastError", "That code is wrong. Check the SMS and try again."); flash.addFlashAttribute("alertsCodeStep", true); }
            case TOO_MANY_ATTEMPTS, EXPIRED -> flash.addFlashAttribute("toastError", "That code has expired. Ask for a new one.");
            case FAILED -> { flash.addFlashAttribute("toastError", "We could not check the code. Please try again."); flash.addFlashAttribute("alertsCodeStep", true); }
            case DISABLED -> flash.addFlashAttribute("toastError", "Free SMS alerts are not available yet.");
        }
        return "redirect:/notifications";
    }
}
