package com.southpawn.bari360.web;

import com.southpawn.bari360.auth.SessionUser;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.tenancy.TenancyService;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** The home page. Signed out it invites people to join; signed in it greets them and offers shortcuts for their role. */
@Controller
public class HomeController {
    public record Shortcut(String label, String href, String icon) {}

    /** What index.html needs about the signed-in person. */
    public record HomeView(String name, boolean demo, List<Shortcut> shortcuts) {}

    private final CurrentUser currentUser;
    private final UserRepository users;
    private final TenancyService tenancy;

    public HomeController(CurrentUser currentUser, UserRepository users, TenancyService tenancy) {
        this.currentUser = currentUser;
        this.users = users;
        this.tenancy = tenancy;
    }

    @GetMapping("/")
    public String home(HttpSession session, Model model) {
        model.addAttribute("home", currentUser.get(session).map(this::view).orElse(null));
        return "index";
    }

    private HomeView view(SessionUser me) {
        var user = users.findById(me.id()).orElse(null);
        String name = user == null || user.getName() == null || user.getName().isBlank() ? null : user.getName().trim();
        boolean demo = user != null && user.isDemo();
        return new HomeView(name, demo, shortcutsFor(me));
    }

    private List<Shortcut> shortcutsFor(SessionUser me) {
        var technicians = new Shortcut("Find a technician", "/technicians", "tools");
        return switch (me.role()) {
            case LANDLORD -> List.of(new Shortcut("My building", "/building", "buildings"),
                    new Shortcut("Requests", "/tenancy/requests", "inbox"), technicians);
            case TENANT -> List.of(tenancy.homeFor(me.id()).isPresent()
                            ? new Shortcut("My home", "/me", "house-heart")
                            : new Shortcut("Find my building", "/tenancy/find", "building-add"),
                    technicians);
            case TECHNICIAN -> List.of(new Shortcut("My jobs", "/jobs", "briefcase"),
                    new Shortcut("My profile", "/technician/profile", "wallet2"));
            case ADMIN -> List.of(new Shortcut("Admin dashboard", "/admin", "shield-check"));
            case INSPECTOR -> List.of(new Shortcut("My inspections", "/inspector", "clipboard-check"));
        };
    }
}
