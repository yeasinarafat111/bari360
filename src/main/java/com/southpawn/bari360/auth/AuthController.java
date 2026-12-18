package com.southpawn.bari360.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Phone + 6-digit PIN sign-in and sign-up. Logic lives in AuthService; this only speaks HTTP. */
@Controller
public class AuthController {
    private final AuthService auth;
    private final RememberMeService remember;
    private final boolean demo;

    public AuthController(AuthService auth, RememberMeService remember,
                          @org.springframework.beans.factory.annotation.Value("${bari360.demo.enabled:false}") boolean demo) {
        this.auth = auth;
        this.remember = remember;
        this.demo = demo;
    }

    /** ?role= and ?next= are carried to sign-up; someone already signed in goes straight to a safe ?next=. */
    @GetMapping("/login")
    public String loginPage(@RequestParam(required = false) String role, @RequestParam(required = false) String next,
                            @RequestParam(required = false) String phone, HttpSession session, Model model) {
        String safeNext = SafeRedirect.path(next);
        if (safeNext != null && session.getAttribute(SessionUser.KEY) != null) return "redirect:" + safeNext;
        model.addAttribute("role", roleName(role));
        model.addAttribute("next", safeNext);
        if (demo && phone != null && phone.matches("\\d{13}")) model.addAttribute("phone", phone); // the demo box fills the number in
        return "auth/login";
    }

    @PostMapping("/login")
    public String login(@RequestParam String phone, @RequestParam String pin,
                        @RequestParam(defaultValue = "false") boolean remember,
                        @RequestParam(required = false) String role, @RequestParam(required = false) String next,
                        HttpServletRequest request, HttpServletResponse response, Model model) {
        var r = auth.login(phone, pin);
        switch (r.status()) {
            case LOCKED -> {
                model.addAttribute("error", "Too many wrong PINs. Try again in " + r.minutesLeft() + " minutes.");
                loginModel(model, phone, role, next);
                return "auth/login";
            }
            case BAD_CREDENTIALS -> {
                model.addAttribute("error", "Wrong number or PIN. Check them and try again.");
                loginModel(model, phone, role, next);
                return "auth/login";
            }
            default -> {
                signIn(request, response, r.user(), remember);
                return "redirect:" + SafeRedirect.pathOr(next, "/");
            }
        }
    }

    @GetMapping("/signup")
    public String signupPage(@RequestParam(required = false) String role, @RequestParam(required = false) String next,
                             Model model) {
        model.addAttribute("role", roleName(role));
        model.addAttribute("next", SafeRedirect.path(next));
        return "auth/signup";
    }

    /** role: LANDLORD, TENANT or TECHNICIAN. Never ADMIN or INSPECTOR: AuthService refuses them. */
    @PostMapping("/signup")
    public String signup(@RequestParam String phone, @RequestParam String pin, @RequestParam String role,
                         @RequestParam(required = false) String name, @RequestParam(required = false) String next,
                         HttpServletRequest request, HttpServletResponse response, Model model) {
        Role r = parse(role);
        var result = auth.register(phone, pin, r, name);
        String error = switch (result.status()) {
            case OK -> null;
            case BAD_PHONE -> "Enter a valid mobile number like 01XXXXXXXXX.";
            case BAD_PIN -> "Your PIN must be exactly 6 digits.";
            case BAD_ROLE -> "Choose landlord, tenant or technician.";
            case TAKEN -> "This number already has an account. Sign in instead.";
            case RESERVED -> "This number cannot be used to sign up. Contact Bari360 support.";
        };
        if (error != null) {
            model.addAttribute("error", error);
            model.addAttribute("phone", phone);
            model.addAttribute("name", name);
            model.addAttribute("role", roleName(role));
            model.addAttribute("next", SafeRedirect.path(next));
            return "auth/signup";
        }
        signIn(request, response, result.user(), false);
        // A landlord binds to Applink once, right after sign-up (consent, then OTP). Nobody else makes an Applink call here.
        if (r == Role.LANDLORD) return "redirect:/plan";
        if (r == Role.TECHNICIAN) return "redirect:" + SafeRedirect.pathOr(next, "/technicians/apply");
        return "redirect:" + SafeRedirect.pathOr(next, "/");
    }

    private void signIn(HttpServletRequest request, HttpServletResponse response, User user, boolean rememberMe) {
        HttpSession session = request.getSession(true);
        request.changeSessionId(); // avoid session fixation
        session.setAttribute(SessionUser.KEY, new SessionUser(user.getId(), user.getPhone(), user.getRole()));
        if (rememberMe) {
            response.addHeader("Set-Cookie", RememberMeFilter.header(remember.issue(user.getId()), request.isSecure()));
        }
    }

    /** The "Try the demo" box is shown on the login page only while BARI360_DEMO_DATA=true. */
    @org.springframework.web.bind.annotation.ModelAttribute("demoEnabled")
    boolean demoEnabled() {
        return demo;
    }

    private static void loginModel(Model model, String phone, String role, String next) {
        model.addAttribute("phone", phone);
        model.addAttribute("role", roleName(role));
        model.addAttribute("next", SafeRedirect.path(next));
    }

    /** TENANT, LANDLORD or TECHNICIAN for the form; anything else (including ADMIN) shows as TENANT. */
    private static String roleName(String role) {
        Role r = parse(role == null ? "" : role);
        return r == Role.LANDLORD || r == Role.TECHNICIAN ? r.name() : "TENANT";
    }

    private static Role parse(String role) {
        try {
            return Role.valueOf(role.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
