package edu.stusystem.controller;

import edu.stusystem.aop.Audited;
import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.admin.AccountImportService;
import edu.stusystem.service.admin.DomainCreateService;
import edu.stusystem.service.common.identity.IdentityService;
import edu.stusystem.service.admin.TeachingAdminService;
import edu.stusystem.service.common.file.XlsxWorkbookWriter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/accounts")
@PreAuthorize("hasRole('ADMIN')")
public class AdminAccountController {
    private final DomainCreateService domainCreate;
    private final TeachingAdminService teachingAdmin;
    private final IdentityService identity;
    private final AccountImportService imports;
    private final XlsxWorkbookWriter workbooks;

    public AdminAccountController(DomainCreateService domainCreate, TeachingAdminService teachingAdmin,
                                  IdentityService identity, AccountImportService imports, XlsxWorkbookWriter workbooks) {
        this.domainCreate = domainCreate;
        this.teachingAdmin = teachingAdmin;
        this.identity = identity;
        this.imports = imports;
        this.workbooks = workbooks;
    }

    @GetMapping
    Object list(@AuthenticationPrincipal CurrentUser user,
                @RequestParam(required = false) String keyword,
                @RequestParam(required = false) String role,
                @RequestParam(required = false) String status,
                @RequestParam(defaultValue = "1") int page,
                @RequestParam(defaultValue = "20") int pageSize) {
        return envelope(teachingAdmin.accountPage(user, keyword, role, status, page, pageSize));
    }

    @GetMapping("/{id}")
    Object detail(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
        return envelope(identity.adminAccount(user, id));
    }

    @PatchMapping("/{id}")
    Object updateProfile(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
                         @RequestBody Map<String,Object> body) {
        return envelope(identity.updateAdminAccountProfile(user, id, body));
    }

    @DeleteMapping("/{id}")
    Object delete(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
        return envelope(identity.deleteAdminAccount(user, id));
    }

    @PostMapping
    Object create(@AuthenticationPrincipal CurrentUser user, @RequestBody Map<String,Object> body) {
        return envelope(domainCreate.create(user, "accounts", body));
    }

    @GetMapping("/import-template")
    ResponseEntity<byte[]> importTemplate() {
        return xlsx("accounts-import-template.xlsx", "用户导入", List.of("学号/工号", "用户名", "姓名", "邮箱", "手机号", "角色", "状态"), List.of());
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    Object importAccounts(@AuthenticationPrincipal CurrentUser user, @RequestPart("file") MultipartFile file,
                          @RequestParam("temporaryPassword") String temporaryPassword) {
        return envelope(imports.importAccounts(user, file, temporaryPassword));
    }

    @GetMapping("/export")
    @Audited(action = "ACCOUNT_EXPORT", targetType = "account_export")
    ResponseEntity<byte[]> export(@AuthenticationPrincipal CurrentUser user,
                                  @RequestParam(required = false) String keyword,
                                  @RequestParam(required = false) String role,
                                  @RequestParam(required = false) String status) {
        var rows = teachingAdmin.accountExportRows(user, keyword, role, status).stream().map(row -> List.of(
                text(row.get("business_no")), text(row.get("username")), text(row.get("real_name")),
                text(row.get("email")), text(row.get("phone")), text(row.get("role")), text(row.get("status")))).toList();
        return xlsx("accounts.xlsx", "用户", List.of("学号/工号", "用户名", "姓名", "邮箱", "手机号", "角色", "状态"), rows);
    }

    @PutMapping("/{id}/role")
    Object changeRole(@AuthenticationPrincipal CurrentUser user, @PathVariable long id, @RequestBody Map<String,Object> body) {
        return envelope(identity.changeRole(user, id, stringField(body, "role")));
    }

    @PutMapping("/{id}/status")
    Object changeStatus(@AuthenticationPrincipal CurrentUser user, @PathVariable long id, @RequestBody Map<String,Object> body) {
        return envelope(identity.changeStatus(user, id, stringField(body, "status")));
    }

    @PutMapping("/{id}/password")
    Object resetPassword(@AuthenticationPrincipal CurrentUser user, @PathVariable long id, @RequestBody Map<String,Object> body) {
        return envelope(identity.resetPassword(user, id, stringField(body, "newPassword")));
    }

    @PutMapping("/{id}/{scopeType}/{targetId}")
    Object assign(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
                  @PathVariable String scopeType, @PathVariable long targetId) {
        teachingAdmin.assign(user, id, scopeType, targetId);
        return envelope(Map.of("assigned", true));
    }

    @GetMapping("/{id}/course-scope")
    Object courseScope(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
        return envelope(teachingAdmin.courseScope(user, id));
    }

    @PutMapping("/{id}/course-scope")
    Object replaceCourseScope(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
                              @RequestBody Map<String, List<Long>> body) {
        return envelope(teachingAdmin.replaceCourseScope(user, id, body.get("courseIds")));
    }

    @GetMapping("/{id}/class-scope")
    Object classScope(@AuthenticationPrincipal CurrentUser user, @PathVariable long id) {
        return envelope(teachingAdmin.classScope(user, id));
    }

    @PutMapping("/{id}/class-scope")
    Object replaceClassScope(@AuthenticationPrincipal CurrentUser user, @PathVariable long id,
                             @RequestBody Map<String, List<Long>> body) {
        return envelope(teachingAdmin.replaceClassScope(user, id, body.get("classIds")));
    }

    private ResponseEntity<byte[]> xlsx(String filename, String sheet, List<String> headers, List<List<String>> rows) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
                .body(workbooks.write(sheet, headers, rows));
    }

    private static Object envelope(Object data) { return Map.of("success", true, "data", data); }
    private static String text(Object value) { return value == null ? "" : value.toString(); }
    private static String stringField(Map<String,Object> body, String field) {
        Object value = body.get(field);
        if (!(value instanceof String text) || text.isBlank()) throw new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, "FIELD_REQUIRED", field + "不能为空");
        return text;
    }
}
