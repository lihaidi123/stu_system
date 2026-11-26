package edu.stusystem.controller;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.AccountImportService;
import edu.stusystem.service.DomainService;
import edu.stusystem.service.IdentityService;
import edu.stusystem.service.XlsxWorkbookWriter;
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
    private final DomainService domain;
    private final IdentityService identity;
    private final AccountImportService imports;
    private final XlsxWorkbookWriter workbooks;

    public AdminAccountController(DomainService domain, IdentityService identity, AccountImportService imports, XlsxWorkbookWriter workbooks) {
        this.domain = domain;
        this.identity = identity;
        this.imports = imports;
        this.workbooks = workbooks;
    }

    @GetMapping
    Object list() { return envelope(domain.accounts()); }

    @PostMapping
    Object create(@AuthenticationPrincipal CurrentUser user, @RequestBody Map<String,Object> body) {
        return envelope(domain.create(user, "accounts", body));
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
    ResponseEntity<byte[]> export(@AuthenticationPrincipal CurrentUser user,
                                  @RequestParam(required = false) String keyword,
                                  @RequestParam(required = false) String role,
                                  @RequestParam(required = false) String status) {
        var rows = domain.accountExportRows(user, keyword, role, status).stream().map(row -> List.of(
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
        domain.assign(user, id, scopeType, targetId);
        return envelope(Map.of("assigned", true));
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
