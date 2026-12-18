package com.southpawn.bari360.web;

import com.southpawn.bari360.auth.SessionUser;
import com.southpawn.bari360.technician.EvidenceAccessService;
import jakarta.servlet.http.HttpSession;
import java.util.Optional;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

/** Serves uploaded evidence images only to authorised users (owner, admin, inspector, job parties). */
@Controller
public class EvidenceController {
    private final EvidenceAccessService access;
    private final CurrentUser currentUser;

    public EvidenceController(EvidenceAccessService access, CurrentUser currentUser) {
        this.access = access;
        this.currentUser = currentUser;
    }

    @GetMapping("/evidence/{id}")
    public ResponseEntity<Resource> get(@PathVariable Long id, HttpSession session) {
        Optional<SessionUser> user = currentUser.get(session);
        if (user.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        var meta = access.findMetadata(id);
        if (meta.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        var loaded = access.loadFor(user.get(), id);
        if (loaded.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(loaded.get().metadata().getContentType()))
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore())
                .body(loaded.get().resource());
    }
}
