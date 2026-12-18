package com.southpawn.bari360.web;

import com.southpawn.bari360.applink.PlanView;
import com.southpawn.bari360.applink.SubscriptionService;
import com.southpawn.bari360.applink.dto.PlanOtpForm;
import com.southpawn.bari360.auth.Role;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** The landlord plan: start, confirm with the OTP, see status. Logic lives in SubscriptionService. */
@Controller
public class PlanController {

    private final SubscriptionService plans;
    private final CurrentUser currentUser;

    public PlanController(SubscriptionService plans, CurrentUser currentUser) {
        this.plans = plans;
        this.currentUser = currentUser;
    }

    @ModelAttribute("consentText")
    String consentText() {
        return SubscriptionService.CONSENT_TEXT;
    }

    @GetMapping("/plan")
    public String plan(HttpSession s, Model model) {
        var u = currentUser.get(s, Role.LANDLORD);
        if (u.isEmpty()) return "redirect:/login";
        model.addAttribute("plan", plans.view(u.get().id()));
        return "plan/index";
    }

    @PostMapping("/plan/start")
    public String start(@RequestParam(defaultValue = "false") boolean consent, HttpSession s, RedirectAttributes flash) {
        var u = currentUser.get(s, Role.LANDLORD);
        if (u.isEmpty()) return "redirect:/login";
        switch (plans.startPlan(u.get().id(), u.get().phone(), consent)) {
            case OTP_SENT -> flash.addFlashAttribute("toastOk", "We sent a code to your phone.");
            case ALREADY_ACTIVE -> flash.addFlashAttribute("toastOk", "Your plan is already active.");
            case TOO_SOON -> flash.addFlashAttribute("toastError", "Please wait a minute before asking for another code.");
            case CONSENT_REQUIRED -> flash.addFlashAttribute("toastError", "Tick the box to agree to the daily charge, then try again.");
            case FAILED -> flash.addFlashAttribute("toastError", "We could not send the code. Please try again.");
        }
        return "redirect:/plan";
    }

    @PostMapping("/plan/verify")
    public String verify(@Valid PlanOtpForm form, BindingResult result, HttpSession s, Model model,
                         RedirectAttributes flash) {
        var u = currentUser.get(s, Role.LANDLORD);
        if (u.isEmpty()) return "redirect:/login";
        if (result.hasErrors()) {
            model.addAttribute("plan", plans.view(u.get().id()));
            model.addAttribute("errors", FormErrors.of(result));
            return "plan/index";
        }
        switch (plans.verifyOtp(u.get().id(), u.get().phone(), form.otp())) {
            case ACTIVATED -> flash.addFlashAttribute("toastOk", "Your plan is active.");
            case PENDING -> flash.addFlashAttribute("toastOk", "Code accepted. Your plan will be active shortly.");
            case WRONG_OTP -> flash.addFlashAttribute("toastError", "That code is wrong. Check the SMS and try again.");
            case TOO_MANY_ATTEMPTS -> flash.addFlashAttribute("toastError", "Too many wrong codes. Start the plan again for a new code.");
            case EXPIRED -> flash.addFlashAttribute("toastError", "That code has expired. Start the plan again for a new code.");
            case FAILED -> flash.addFlashAttribute("toastError", "We could not check the code. Please try again.");
        }
        return "redirect:/plan";
    }

    /** Step 1 of stopping: a page that asks "are you sure?". Nothing changes on GET. */
    @GetMapping("/plan/stop")
    public String confirmStop(HttpSession s) {
        return currentUser.get(s, Role.LANDLORD).isEmpty() ? "redirect:/login" : "plan/stop";
    }

    @PostMapping("/plan/stop")
    public String stop(HttpSession s, RedirectAttributes flash) {
        var u = currentUser.get(s, Role.LANDLORD);
        if (u.isEmpty()) return "redirect:/login";
        switch (plans.stopPlanAndConfirm(u.get().id(), u.get().phone())) {
            case STOPPED -> flash.addFlashAttribute("toastOk", "Your plan is stopped. We sent you an SMS to confirm.");
            case FAILED -> flash.addFlashAttribute("toastError", "We could not stop your plan. Please try again in a minute.");
        }
        return "redirect:/plan";
    }

    @GetMapping("/plan/blocked")
    public String blocked(HttpSession s) {
        return currentUser.get(s, Role.LANDLORD).isEmpty() ? "redirect:/login" : "plan/blocked";
    }
}
