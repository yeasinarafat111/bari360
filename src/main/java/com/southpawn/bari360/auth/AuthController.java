package com.southpawn.bari360.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

@Controller
public class AuthController {

    private final SignInService service;

    public AuthController(SignInService service) {
        this.service = service;
    }

    @GetMapping("/login")
    public String login() {
        return "auth/login";
    }

    @PostMapping("/auth/request-code")
    @ResponseBody
    public ResponseEntity<Map<String, String>> requestCode(@RequestParam String phone) {
        return switch (service.requestCode(phone)) {
            case SENT -> ResponseEntity.ok(Map.of("status", "sent"));
            case BAD_PHONE -> ResponseEntity.badRequest().body(Map.of("error", "Enter a valid number like 01XXXXXXXXX"));
            case TOO_SOON -> ResponseEntity.status(429).body(Map.of("error", "Please wait 30 seconds before requesting a new code"));
            case SEND_FAILED -> ResponseEntity.status(502).body(Map.of("error", "Could not send SMS, try again"));
        };
    }

    @PostMapping("/auth/verify-code")
    @ResponseBody
    public ResponseEntity<Map<String, String>> verifyCode(@RequestParam String phone, @RequestParam String code,
                                                          @RequestParam(required = false) Role role,
                                                          HttpSession session,
                                                          HttpServletRequest request) {
        // Self-signup may only pick LANDLORD or TENANT.
        Role r = role == Role.LANDLORD ? Role.LANDLORD : Role.TENANT;
        var user = service.verifyCode(phone, code, r);
        if (user.isEmpty()) return ResponseEntity.status(401).body(Map.of("error", "Wrong or expired code"));
        request.changeSessionId(); // avoid session fixation
        session.setAttribute(SessionUser.KEY,
                new SessionUser(user.get().getId(), user.get().getPhone(), user.get().getRole()));
        return ResponseEntity.ok(Map.of("status", "ok", "role", user.get().getRole().name()));
    }
}
