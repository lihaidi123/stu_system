package edu.stusystem.controller;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.counselor.CounselorService;
import edu.stusystem.service.admin.DomainCreateService;
import edu.stusystem.service.common.grade.DerivedDataService;
import edu.stusystem.service.admin.TeachingAdminService;
import edu.stusystem.service.admin.TeachingCatalogService;
import edu.stusystem.service.admin.StudentAccountBatchService;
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
    private final TeachingCatalogService catalog;
    private final CounselorService counselors;
    private final StudentAccountBatchService studentAccounts;

    public TeachingAdminController(DomainCreateService domainCreate, DerivedDataService derivedData,
                                   TeachingAdminService teachingAdmin, TeachingCatalogService catalog, CounselorService counselors,
                                   StudentAccountBatchService studentAccounts) {
        this.domainCreate = domainCreate;
        this.derivedData = derivedData;
        this.teachingAdmin = teachingAdmin;
        this.catalog = catalog;
        this.counselors = counselors;
        this.studentAccounts = studentAccounts;
    }

    @GetMapping("/admin/{kind}")
    @PreAuthorize("hasRole('ADMIN')")
    Object list(@PathVariable String kind,
                @RequestParam(required = false) String keyword,
                @RequestParam(required = false) Long departmentId,
                @RequestParam(required = false) Integer entryYear,
                @RequestParam(required = false) String academicYear,
                @RequestParam(defaultValue = "1") int page,
                @RequestParam(defaultValue = "20") int pageSize) {
        if (java.util.List.of("departments", "classes", "courses", "terms").contains(kind)) {
            return envelope(teachingAdmin.catalogPage(kind, keyword, departmentId, entryYear,
                    academicYear, page, pageSize));
        }
        return envelope(teachingAdmin.list(kind));
    }

    @PostMapping("/admin/{kind}")
    @PreAuthorize("hasRole('ADMIN')")
    Object create(@AuthenticationPrincipal CurrentUser user, @PathVariable String kind, @RequestBody Map<String,Object> body) {
        return envelope(domainCreate.create(user, kind, body));
    }

    @PostMapping("/admin/student-accounts")
    @PreAuthorize("hasRole('ADMIN')")
    Object generateStudentAccounts(@AuthenticationPrincipal CurrentUser user, @RequestBody Map<String,Object> body) {
        return envelope(studentAccounts.generate(user, body));
    }

    @GetMapping("/admin/{kind}/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    Object getCatalogItem(@AuthenticationPrincipal CurrentUser user, @PathVariable String kind, @PathVariable long id) {
        return envelope(catalog.get(user, kind, id));
    }

    @PatchMapping("/admin/{kind}/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    Object updateCatalogItem(@AuthenticationPrincipal CurrentUser user, @PathVariable String kind, @PathVariable long id,
                             @RequestBody Map<String,Object> body) {
        return envelope(catalog.update(user, kind, id, body));
    }

    @DeleteMapping("/admin/{kind}/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    Object deleteCatalogItem(@AuthenticationPrincipal CurrentUser user, @PathVariable String kind, @PathVariable long id) {
        return envelope(catalog.delete(user, kind, id));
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
