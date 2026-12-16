package edu.stusystem.service.common.ai;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.service.admin.TeachingAdminService;
import edu.stusystem.service.common.scope.ScopedQueryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiAdministrativeWriteToolTest {
    @Mock AiWriteDraftService drafts;
    @Mock AiCredentialBoundedExecutor credentials;
    @Mock ScopedQueryService queries;
    @Mock TeachingAdminService teaching;
    @Mock AiCredentialReference credential;

    @Test
    void optionListingAcceptsSingularResourceNames() {
        CurrentUser admin = new CurrentUser(1, "synthetic-admin", "Synthetic Admin", "ADMIN", 1, null);
        when(queries.students(admin, null, "Seed Student 098", 1, 50)).thenReturn(Map.of(
                "items", List.of(Map.of("id", "9898", "full_name", "Seed Student 098", "class_name", "Seed Class 08")),
                "total", 1L));
        var session = new AiAdministrativeWriteTool(drafts, credentials, queries, teaching)
                .session(admin, credential, UUID.randomUUID(), new AtomicBoolean());
        var list = session.callbacks().stream()
                .filter(callback -> "list_visible_admin_options".equals(callback.getToolDefinition().name()))
                .findFirst().orElseThrow();

        String result = list.call("{\"resource\":\"student\",\"keyword\":\"Seed Student 098\",\"role\":null}");

        assertThat(result).contains("Seed Student 098", "Seed Class 08").doesNotContain("9898", "SEED-STU-098");
    }

    @Test
    void optionListingReportsInvalidResourceWithoutGuessing() {
        CurrentUser admin = new CurrentUser(1, "synthetic-admin", "Synthetic Admin", "ADMIN", 1, null);
        var session = new AiAdministrativeWriteTool(drafts, credentials, queries, teaching)
                .session(admin, credential, UUID.randomUUID(), new AtomicBoolean());
        var list = session.callbacks().stream()
                .filter(callback -> "list_visible_admin_options".equals(callback.getToolDefinition().name()))
                .findFirst().orElseThrow();

        String result = list.call("{\"resource\":\"widgets\",\"keyword\":\"Seed Student 098\",\"role\":null}");

        assertThat(result).contains("students", "accounts", "departments", "classes", "courses");
        verify(queries, never()).students(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void studentDeleteDraftIncludesAccountUnbind() {
        CurrentUser admin = new CurrentUser(1, "synthetic-admin", "Synthetic Admin", "ADMIN", 1, null);
        when(teaching.list("classes")).thenReturn(List.of(Map.of("id", "9108", "name", "Seed Class 08")));
        when(queries.students(admin, 9108L, "Seed Student 098", 1, 50)).thenReturn(Map.of(
                "items", List.of(Map.of("id", "9898", "full_name", "Seed Student 098", "class_name", "Seed Class 08")),
                "total", 1L));
        UUID draftId = UUID.randomUUID();
        when(drafts.prepare(org.mockito.ArgumentMatchers.eq(admin), org.mockito.ArgumentMatchers.eq(credential),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq("STUDENT_DELETE"),
                org.mockito.ArgumentMatchers.anyMap()))
                .thenReturn(Map.of("draftId", draftId.toString()));
        var session = new AiAdministrativeWriteTool(drafts, credentials, queries, teaching)
                .session(admin, credential, UUID.randomUUID(), new AtomicBoolean());
        var prepare = session.callbacks().stream()
                .filter(callback -> "prepare_student_delete".equals(callback.getToolDefinition().name()))
                .findFirst().orElseThrow();

        String result = prepare.call("{\"studentName\":\"Seed Student 098\",\"className\":\"Seed Class 08\"}");

        assertThat(result).contains("变更草稿已准备").doesNotContain("无法准备");
        verify(drafts).prepare(org.mockito.ArgumentMatchers.eq(admin), org.mockito.ArgumentMatchers.eq(credential),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq("STUDENT_DELETE"),
                org.mockito.ArgumentMatchers.eq(Map.of("studentId", "9898", "unbindAccount", true)));
    }

    @Test
    void duplicateOrUnknownVisibleNameCannotPrepareAdministrativeDraft() {
        CurrentUser admin = new CurrentUser(1, "synthetic-admin", "Synthetic Admin", "ADMIN", 1, null);
        when(teaching.list("departments")).thenReturn(List.of(
                Map.of("id", "10", "name", "Shared Department"),
                Map.of("id", "11", "name", "Shared Department")));
        doNothing().when(credentials).verifyCurrent(credential);
        var session = new AiAdministrativeWriteTool(drafts, credentials, queries, teaching)
                .session(admin, credential, UUID.randomUUID(), new AtomicBoolean());
        var prepareStudent = session.callbacks().stream()
                .filter(callback -> "prepare_student_create".equals(callback.getToolDefinition().name()))
                .findFirst().orElseThrow();

        String duplicate = prepareStudent.call("{\"fullName\":\"Synthetic Student\",\"gender\":\"FEMALE\","
                + "\"departmentName\":\"Shared Department\",\"className\":\"Synthetic Class\",\"major\":\"Math\"}");
        String missing = prepareStudent.call("{\"fullName\":\"Synthetic Student\",\"gender\":\"FEMALE\","
                + "\"departmentName\":\"Missing Department\",\"className\":\"Synthetic Class\",\"major\":\"Math\"}");

        assertThat(duplicate).isEqualTo(missing)
                .contains("无法准备该变更")
                .doesNotContain("Shared Department", "Missing Department", "10", "11");

        when(teaching.accountPage(admin, "Duplicate Teacher", "TEACHER", null, 1, 50))
                .thenReturn(Map.of("items", List.of(
                        Map.of("id", "21", "real_name", "Duplicate Teacher", "role", "TEACHER"),
                        Map.of("id", "22", "real_name", "Duplicate Teacher", "role", "TEACHER")), "total", 2L));
        when(teaching.accountPage(admin, "Missing Teacher", "TEACHER", null, 1, 50))
                .thenReturn(Map.of("items", List.of(), "total", 0L));
        when(teaching.accountPage(admin, "Known Counselor", "TEACHER", null, 1, 50))
                .thenReturn(Map.of("items", List.of(), "total", 0L));
        var updateSession = new AiAdministrativeWriteTool(drafts, credentials, queries, teaching)
                .session(admin, credential, UUID.randomUUID(), new AtomicBoolean());
        var prepareAccountUpdate = updateSession.callbacks().stream()
                .filter(callback -> "prepare_account_update".equals(callback.getToolDefinition().name()))
                .findFirst().orElseThrow();
        String duplicateStaff = prepareAccountUpdate.call("{\"accountName\":\"Duplicate Teacher\",\"role\":\"TEACHER\","
                + "\"realName\":\"Changed Name\",\"status\":null}");
        String missingStaff = prepareAccountUpdate.call("{\"accountName\":\"Missing Teacher\",\"role\":\"TEACHER\","
                + "\"realName\":\"Changed Name\",\"status\":null}");
        String wrongRoleStaff = prepareAccountUpdate.call("{\"accountName\":\"Known Counselor\",\"role\":\"TEACHER\","
                + "\"realName\":\"Changed Name\",\"status\":null}");
        assertThat(duplicateStaff).isEqualTo(missingStaff).isEqualTo(wrongRoleStaff)
                .contains("无法准备该变更")
                .doesNotContain("Duplicate Teacher", "Missing Teacher", "Known Counselor", "21", "22");

        when(teaching.accountPage(admin, "Synthetic Teacher", "TEACHER", null, 1, 50))
                .thenReturn(Map.of("items", List.of(Map.of("id", "2", "real_name", "Synthetic Teacher", "role", "TEACHER")),
                        "total", 1L));
        when(teaching.accountPage(admin, "Synthetic Counselor", "TEACHER", null, 1, 50))
                .thenReturn(Map.of("items", List.of(), "total", 0L));
        when(teaching.list("classes")).thenReturn(List.of(Map.of("id", "11", "name", "Visible Class"),
                Map.of("id", "12", "name", "Duplicate Class"), Map.of("id", "13", "name", "Duplicate Class")));
        var scopeSession = new AiAdministrativeWriteTool(drafts, credentials, queries, teaching)
                .session(admin, credential, UUID.randomUUID(), new AtomicBoolean());
        var prepareClassScope = scopeSession.callbacks().stream()
                .filter(callback -> "prepare_class_scope_replace".equals(callback.getToolDefinition().name()))
                .findFirst().orElseThrow();
        String unknownClass = prepareClassScope.call("{\"accountName\":\"Synthetic Teacher\",\"role\":\"TEACHER\","
                + "\"classNames\":[\"Missing Class\"]}");
        String unknownAccount = prepareClassScope.call("{\"accountName\":\"Missing Teacher\",\"role\":\"TEACHER\","
                + "\"classNames\":[\"Visible Class\"]}");
        String mismatchedAccountRole = prepareClassScope.call("{\"accountName\":\"Synthetic Counselor\",\"role\":\"TEACHER\","
                + "\"classNames\":[\"Visible Class\"]}");
        String duplicateClass = prepareClassScope.call("{\"accountName\":\"Synthetic Teacher\",\"role\":\"TEACHER\","
                + "\"classNames\":[\"Duplicate Class\"]}");
        assertThat(unknownClass).isEqualTo(unknownAccount).isEqualTo(mismatchedAccountRole).isEqualTo(duplicateClass)
                .contains("无法准备该变更")
                .doesNotContain("Missing Class", "Missing Teacher", "Synthetic Counselor", "Visible Class", "Duplicate Class",
                        "Synthetic Teacher", "11", "12", "13", "2");
        verify(drafts, never()).prepare(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyMap());
    }
}
