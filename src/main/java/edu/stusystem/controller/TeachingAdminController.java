package edu.stusystem.controller;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.DomainService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class TeachingAdminController {
    private final DomainService domain;

    public TeachingAdminController(DomainService domain) {
        this.domain = domain;
    }

    @GetMapping("/admin/{kind}")
    @PreAuthorize("hasRole('ADMIN')")
    Object list(@PathVariable String kind) { return envelope(domain.list(kind)); }

    @PostMapping("/admin/{kind}")
    @PreAuthorize("hasRole('ADMIN')")
    Object create(@AuthenticationPrincipal CurrentUser user, @PathVariable String kind, @RequestBody Map<String,Object> body) {
        return envelope(domain.create(user, kind, body));
    }

    @GetMapping("/admin/audit-events")
    @PreAuthorize("hasRole('ADMIN')")
    Object auditEvents(@RequestParam(defaultValue = "100") int limit) { return envelope(domain.auditEvents(limit)); }

    @GetMapping("/admin/classes/statistics")
    @PreAuthorize("hasRole('ADMIN')")
    Object classStatistics(@RequestParam(required = false) Long departmentId, @RequestParam(required = false) Integer entryYear) {
        return envelope(domain.classStatistics(departmentId, entryYear));
    }

    @PostMapping("/admin/derived-data/rebuild")
    @PreAuthorize("hasRole('ADMIN')")
    Object rebuildDerivedData(@AuthenticationPrincipal CurrentUser user) { return envelope(domain.rebuildDerivedData(user)); }

    @GetMapping("/scope/options")
    Object options(@AuthenticationPrincipal CurrentUser user) { return envelope(domain.options(user)); }

    private static Object envelope(Object data) { return Map.of("success", true, "data", data); }
}
