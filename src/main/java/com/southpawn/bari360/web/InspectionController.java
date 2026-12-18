package com.southpawn.bari360.web;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.payment.*;
import jakarta.servlet.http.HttpSession;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Inspector: the disputes assigned to them, and the checklist form. Admin can open a report read-only. */
@Controller
public class InspectionController {

    private final DisputeService disputes;
    private final CurrentUser currentUser;

    public InspectionController(DisputeService disputes, CurrentUser currentUser) {
        this.disputes = disputes;
        this.currentUser = currentUser;
    }

    @GetMapping("/inspector")
    public String list(HttpSession s, Model model) {
        var u = currentUser.get(s, Role.INSPECTOR);
        if (u.isEmpty()) return "redirect:/login";
        model.addAttribute("rows", disputes.assignedTo(u.get().id()));
        return "inspector/list";
    }

    @GetMapping("/disputes/{id}/inspection")
    public String show(@PathVariable Long id, HttpSession s, Model model) {
        var u = currentUser.get(s, Role.INSPECTOR, Role.ADMIN);
        if (u.isEmpty()) return "redirect:/login";
        model.addAttribute("view", disputes.inspection(u.get(), id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        model.addAttribute("canRecord", u.get().role() == Role.INSPECTOR);
        return "inspector/inspect";
    }

    @PostMapping("/disputes/{id}/inspection")
    public String record(@PathVariable Long id, @RequestParam Map<String, String> params,
                         @RequestParam(name = "photos", required = false) List<MultipartFile> photos,
                         HttpSession s, RedirectAttributes flash) {
        var u = currentUser.get(s, Role.INSPECTOR);
        if (u.isEmpty()) return "redirect:/login";
        Map<String, Boolean> answers = new HashMap<>();
        Map<String, String> readings = new HashMap<>();
        params.forEach((k, v) -> {
            if (k.startsWith("answer_") && ("yes".equals(v) || "no".equals(v))) answers.put(k.substring(7), "yes".equals(v));
            if (k.startsWith("reading_")) readings.put(k.substring(8), v);
        });
        Verdict verdict = parse(Verdict.class, params.get("verdict"));
        Remedy remedy = parse(Remedy.class, params.get("remedy"));
        try {
            switch (disputes.recordVerdict(u.get().id(), id,
                    new DisputeService.VerdictCommand(verdict, remedy, params.get("note"), answers, readings), photos)) {
                case DONE -> {
                    flash.addFlashAttribute("toastOk", "Verdict recorded. Everyone got a text.");
                    return "redirect:/inspector";
                }
                case BAD_INPUT -> flash.addFlashAttribute("toastError", "Answer every checklist line, add the reading where asked, and choose a verdict (and a remedy if the technician was wrong).");
                case NO_REDO_TECHNICIAN -> flash.addFlashAttribute("toastError", "No other verified technician is free for a redo in this trade. Choose a refund.");
                default -> flash.addFlashAttribute("toastError", "That dispute is not yours to decide, or it is already decided.");
            }
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("toastError", e.getMessage());
        }
        return "redirect:/disputes/" + id + "/inspection";
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String value) {
        if (value == null) return null;
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
