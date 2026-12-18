package com.southpawn.bari360.web;

import com.southpawn.bari360.config.SupportProperties;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Public pages every user can reach without signing in: terms, privacy and how to get help. */
@Controller
public class LegalController {

    private final SupportProperties support;

    public LegalController(SupportProperties support) {
        this.support = support;
    }

    @GetMapping("/terms")
    public String terms() {
        return "legal/terms";
    }

    @GetMapping("/privacy")
    public String privacy(Model model) {
        addSupport(model);
        return "legal/privacy";
    }

    @GetMapping("/support")
    public String support(Model model) {
        addSupport(model);
        return "legal/support";
    }

    private void addSupport(Model model) {
        model.addAttribute("supportPhone", support.phoneOrNull());
        model.addAttribute("supportEmail", support.emailOrNull());
    }
}
