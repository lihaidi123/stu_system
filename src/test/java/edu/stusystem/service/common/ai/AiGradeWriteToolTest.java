package edu.stusystem.service.common.ai;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.entity.scope.ScopeResource;
import edu.stusystem.service.common.scope.ScopedQueryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiGradeWriteToolTest {
    @Mock AiWriteDraftService drafts;
    @Mock AiCredentialBoundedExecutor credentials;
    @Mock AiCredentialReference credential;
    @Mock ScopedQueryService queries;
    @Mock AiMessageSafetyGuard safety;

    @Test
    void teacherToolPreparesOnlyOneDraftAndDoesNotReturnItsPreviewToTheModel() {
        CurrentUser teacher = new CurrentUser(7, "teacher", "Teacher", "TEACHER", 2, null);
        UUID conversationId = UUID.randomUUID();
        UUID draftId = UUID.randomUUID();
        when(queries.students(eq(teacher), eq(11L), eq("Visible Student"), eq(1), eq(50)))
                .thenReturn(Map.of("items", List.of(Map.of("id", "43", "full_name", "Visible Student")), "total", 1L));
        when(queries.options(eq(teacher), eq(ScopeResource.STUDENT), eq("Visible"), eq(1), eq(50)))
                .thenReturn(Map.of("items", List.of(Map.of("id", "43", "name", "Visible Student")), "total", 1L));
        when(queries.options(eq(teacher), eq(ScopeResource.CLASS), eq("Visible"), eq(1), eq(50)))
                .thenReturn(Map.of("items", List.of(Map.of("id", "11", "name", "Visible")), "total", 1L));
        when(queries.options(eq(teacher), eq(ScopeResource.COURSE), eq("Granted course"), eq(1), eq(50)))
                .thenReturn(Map.of("items", List.of(Map.of("id", "21", "name", "Granted course")), "total", 1L));
        when(queries.options(eq(teacher), eq(ScopeResource.TERM), eq("Synthetic term 1"), eq(1), eq(50)))
                .thenReturn(Map.of("items", List.of(Map.of("id", "31", "name", "Synthetic term 1")), "total", 1L));
        when(drafts.prepare(eq(teacher), eq(credential), eq(conversationId), eq("GRADE_CREATE"), anyMap()))
                .thenReturn(Map.of("draftId", draftId.toString(), "expiresAt", "2026-12-06T15:00:00Z",
                        "targetAfter", Map.of("student", Map.of("name", "Visible Student"))));
        doNothing().when(credentials).verifyCurrent(credential);
        when(safety.validateOutput(anyString())).thenAnswer(call -> call.getArgument(0));

        var session = new AiGradeWriteTool(drafts, credentials, queries, safety).session(teacher, credential, conversationId);
        assertThat(session.callbacks()).hasSize(4);
        assertThat(session.callbacks().get(1).getToolDefinition().name()).isEqualTo("prepare_grade_create");
        String optionResponse = session.callbacks().getFirst().call("""
                {"resource":"STUDENT","keyword":"Visible","page":1,"pageSize":50}
                """);
        String courseResponse = session.callbacks().getFirst().call("""
                {"resource":"courses","keyword":"Granted course","page":1,"pageSize":50}
                """);
        String response = session.callbacks().get(1).call("""
                {"studentName":"Visible Student","className":"Visible","courseName":"Granted course","termName":"Synthetic term 1","score":"88","assessmentType":"EXAM"}
                """);

        assertThat(optionResponse).contains("Visible Student").doesNotContain("\"43\"");
        assertThat(courseResponse).contains("Granted course").doesNotContain("\"21\"");
        assertThat(response).contains("草稿").doesNotContain(draftId.toString(), "Visible Student", "88", "43", "21", "31");
        assertThat(session.draftIds()).containsExactly(draftId);
        var payload = ArgumentCaptor.forClass(Map.class);
        verify(drafts).prepare(eq(teacher), eq(credential), eq(conversationId), eq("GRADE_CREATE"), payload.capture());
        assertThat(payload.getValue()).containsEntry("studentId", "43").containsEntry("score", "88");
    }

    @Test
    void counselorDoesNotReceiveAnyGradeWriteTool() {
        CurrentUser counselor = new CurrentUser(8, "counselor", "Counselor", "COUNSELOR", 0, null);

        var session = new AiGradeWriteTool(drafts, credentials, queries, safety).session(counselor, credential, UUID.randomUUID());

        assertThat(session.callbacks()).isEmpty();
        assertThat(session.draftIds()).isEmpty();
    }
}
