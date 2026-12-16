package edu.stusystem.controller;

import edu.stusystem.aop.AuditAspect;
import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.mapper.audit.AuditEventMapper;
import edu.stusystem.service.admin.AccountImportService;
import edu.stusystem.service.admin.DomainCreateService;
import edu.stusystem.service.admin.TeachingAdminService;
import edu.stusystem.service.common.audit.AuditService;
import edu.stusystem.service.common.file.XlsxWorkbookWriter;
import edu.stusystem.service.common.grade.GradeQueryService;
import edu.stusystem.service.common.identity.IdentityService;
import edu.stusystem.service.counselor.CounselorService;
import edu.stusystem.service.teacher.GradeImportService;
import edu.stusystem.service.teacher.GradeService;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.http.HttpStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExportAuditTest {
    @Test
    void accountWorkbookExportAuditsSuccessAndFailureAroundTheWholeControllerOperation() {
        var events = new ArrayList<AuditEventMapper.AuditEvent>();
        var actor = new CurrentUser(7, "admin", "Synthetic Admin", "ADMIN", 0, null);
        var teachingAdmin = mock(TeachingAdminService.class);
        when(teachingAdmin.accountExportRows(actor, null, null, null)).thenReturn(List.of(
                Map.of("business_no", "A-1", "username", "admin", "real_name", "Admin", "email", "a@example.test", "phone", "", "role", "ADMIN", "status", "ACTIVE")));
        when(teachingAdmin.accountExportRows(actor, null, "INVALID", null))
                .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ROLE", "invalid role"));
        var controller = new AdminAccountController(mock(DomainCreateService.class), teachingAdmin,
                mock(IdentityService.class), mock(AccountImportService.class), new XlsxWorkbookWriter());
        var audited = proxy(controller, events);

        audited.export(actor, null, null, null);
        assertEquals(1, events.size());
        assertEquals("ACCOUNT_EXPORT", events.get(0).action());
        assertEquals("SUCCESS", events.get(0).outcome());

        assertThrows(ApiException.class, () -> audited.export(actor, null, "INVALID", null));
        assertEquals(2, events.size());
        assertEquals("ACCOUNT_EXPORT", events.get(1).action());
        assertEquals("FAILURE", events.get(1).outcome());
        assertEquals("INVALID_ROLE", events.get(1).errorCode());
    }

    @Test
    void gradeWorkbookExportAuditsSuccessAndFailureAroundTheWholeControllerOperation() {
        var events = new ArrayList<AuditEventMapper.AuditEvent>();
        var actor = new CurrentUser(8, "teacher", "Synthetic Teacher", "TEACHER", 0, null);
        var gradeQueries = mock(GradeQueryService.class);
        when(gradeQueries.gradeExportRows(actor, null, null, null, null, null, null, null)).thenReturn(List.of());
        when(gradeQueries.gradeExportRows(actor, null, null, null, null, null,
                new java.math.BigDecimal("101"), null))
                .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SCORE_FILTER", "invalid score filter"));
        var controller = new GradeController(gradeQueries, mock(GradeService.class),
                mock(GradeImportService.class), new XlsxWorkbookWriter(), mock(CounselorService.class));
        var audited = proxy(controller, events);

        audited.exportGrades(actor, null, null, null, null, null, null, null);
        assertEquals(1, events.size());
        assertEquals("GRADE_EXPORT", events.get(0).action());
        assertEquals("SUCCESS", events.get(0).outcome());

        assertThrows(ApiException.class, () -> audited.exportGrades(actor, null, null, null, null,
                null, new java.math.BigDecimal("101"), null));
        assertEquals(2, events.size());
        assertEquals("GRADE_EXPORT", events.get(1).action());
        assertEquals("FAILURE", events.get(1).outcome());
        assertEquals("INVALID_SCORE_FILTER", events.get(1).errorCode());
    }

    private static <T> T proxy(T controller, List<AuditEventMapper.AuditEvent> events) {
        AuditEventMapper mapper = events::add;
        var factory = new AspectJProxyFactory(controller);
        factory.setProxyTargetClass(true);
        factory.addAspect(new AuditAspect(new AuditService(mapper)));
        return factory.getProxy();
    }
}
