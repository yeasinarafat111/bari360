package com.southpawn.bari360.web;

import com.southpawn.bari360.applink.SubscriptionService;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.rent.RentService;
import com.southpawn.bari360.auth.SessionUser;
import com.southpawn.bari360.building.*;
import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class BuildingController {
    private final BuildingRepository buildings;
    private final FlatRepository flats;
    private final BariCodeService codes;
    private final CurrentUser currentUser;
    private final SubscriptionService plans;
    private final RentService rent;

    public BuildingController(BuildingRepository buildings, FlatRepository flats, BariCodeService codes,
                              CurrentUser currentUser, SubscriptionService plans, RentService rent) {
        this.plans = plans;
        this.rent = rent;
        this.buildings = buildings;
        this.flats = flats;
        this.codes = codes;
        this.currentUser = currentUser;
    }

    private Optional<SessionUser> landlord(HttpSession s) {
        return currentUser.get(s).filter(u -> u.role() == Role.LANDLORD);
    }

    @GetMapping("/building")
    public String myBuilding(HttpSession s) {
        var u = landlord(s);
        if (u.isEmpty()) return "redirect:/login";
        List<Building> mine = buildings.findByOwnerId(u.get().id());
        return mine.isEmpty() ? "redirect:/building/new" : "redirect:/building/" + mine.get(0).getId();
    }

    @GetMapping("/building/new")
    public String newForm(HttpSession s) {
        return landlord(s).isEmpty() ? "redirect:/login" : "building/new";
    }

    @PostMapping("/building")
    public String create(@RequestParam String name, @RequestParam double lat, @RequestParam double lng,
                         @RequestParam(required = false) String addressNote, HttpSession s, Model model) {
        var u = landlord(s);
        if (u.isEmpty()) return "redirect:/login";
        if (name.isBlank() || lat < -90 || lat > 90 || lng < -180 || lng > 180) {
            model.addAttribute("error", "Enter a building name and pin the location on the map.");
            return "building/new";
        }
        Building b = new Building();
        b.setOwnerId(u.get().id());
        b.setName(name.trim());
        b.setLat(lat);
        b.setLng(lng);
        b.setAddressNote(addressNote);
        b.setBariCode(codes.generate());
        buildings.save(b);
        model.addAttribute("building", b);
        return "building/created";
    }

    @GetMapping("/building/{id}")
    public String details(@PathVariable Long id, HttpSession s, Model model) {
        var u = landlord(s);
        if (u.isEmpty()) return "redirect:/login";
        model.addAttribute("building", owned(id, u.get()));
        model.addAttribute("flats", flats.findByBuildingId(id));
        model.addAttribute("plan", plans.view(u.get().id()));
        model.addAttribute("rent", rent.thisMonth(u.get().id()));
        return "building/detail";
    }

    @PostMapping("/building/{id}/flats")
    public String addFlat(@PathVariable Long id, @RequestParam String label, @RequestParam BigDecimal monthlyRent,
                          HttpSession s, RedirectAttributes flash) {
        var u = landlord(s);
        if (u.isEmpty()) return "redirect:/login";
        owned(id, u.get());
        if (!label.isBlank() && monthlyRent.signum() >= 0) {
            Flat f = new Flat();
            f.setBuildingId(id);
            f.setLabel(label.trim());
            f.setMonthlyRent(monthlyRent);
            flats.save(f);
            flash.addFlashAttribute("toastOk", "Flat " + f.getLabel() + " added.");
        } else {
            flash.addFlashAttribute("toastError", "Enter a flat label and valid monthly rent.");
        }
        return "redirect:/building/" + id;
    }

    private Building owned(Long id, SessionUser u) {
        Building b = buildings.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!b.getOwnerId().equals(u.id())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return b;
    }

    /** Public: only name and pin. */
    @GetMapping("/find")
    public String find(@RequestParam(required = false) String code, Model model) {
        if (code != null && !code.isBlank()) {
            String c = code.trim();
            model.addAttribute("code", c);
            if (!c.matches("\\d{8}")) {
                model.addAttribute("error", "Bari Code must be 8 digits.");
            } else {
                buildings.findByBariCode(c).ifPresentOrElse(
                        b -> model.addAttribute("name", b.getName())
                                .addAttribute("lat", b.getLat()).addAttribute("lng", b.getLng()),
                        () -> model.addAttribute("error", "No building found for this code."));
            }
        }
        return "building/find";
    }
}
