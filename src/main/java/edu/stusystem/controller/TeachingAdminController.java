package edu.stusystem.controller;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.counselor.CounselorService;
import edu.stusystem.service.admin.DomainCreateService;
import edu.stusystem.service.common.grade.DerivedDataService;
import edu.stusystem.service.admin.TeachingAdminService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class TeachingAdminController {
    private final DomainCreateService domainCreate;
    private final DerivedDataService derivedData;
    private final TeachingAdminService teachingAdmin;
    private final CounselorService counselors;

    public TeachingAdminController(DomainCreateService domainCreate, DerivedDataService derivedData,
                                   TeachingAdminService teachingAdmin, CounselorService counselors) {
        this.domainCreate = domainCreate;
        this.derivedData = derivedData;
        this.teachingAdmin = teachingAdmin;
        this.counselors = counselors;
    }

    @GetMapping("/admin/{kind}")
    @PreAuthorize("hasRole('ADMIN')")
    Object list(@PathVariable String kind) { return envelope(teachingAdmin.list(kind)); }

    @PostMapping("/admin/{kind}")
    @PreAuthorize("hasRole('ADMIN')")
    Object create(@AuthenticationPrincipal CurrentUser user, @PathVariable String kind, @RequestBody Map<String,Object> body) {
        return envelope(domainCreate.create(user, kind, body));
    }

    @GetMapping("/admin/audit-events")
    @PreAuthorize("hasRole('ADMIN')")
    Object auditEvents(@RequestParam(defaultValue = "100") int limit) { return envelope(teachingAdmin.auditEvents(limit)); }

    @GetMapping("/admin/classes/statistics")
    @PreAuthorize("hasRole('ADMIN')")
    Object classStatistics(@RequestParam(required = false) Long departmentId, @RequestParam(required = false) Integer entryYear) {
        return envelope(teachingAdmin.classStatistics(departmentId, entryYear));
    }

    @PostMapping("/admin/derived-data/rebuild")
    @PreAuthorize("hasRole('ADMIN')")
    Object rebuildDerivedData(@AuthenticationPrincipal CurrentUser user) { return envelope(derivedData.rebuildDerivedData(user)); }

    @GetMapping("/scope/options")
    Object options(@AuthenticationPrincipal CurrentUser user) {
        return envelope("COUNSELOR".equals(user.role()) ? counselors.options(user) : teachingAdmin.options(user));
    }

    private static Object envelope(Object data) { return Map.of("success", true, "data", data); }
}
