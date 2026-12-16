package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.common.scope.QueryScopeGuard;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class AiPermissionExplanationServiceTest {
    private final QueryScopeGuard guard = mock(QueryScopeGuard.class);
    private final AiPermissionExplanationService service = new AiPermissionExplanationService(guard);

    @Test
    void fourRoleRulesUseOnlyCurrentServerIdentityAndLimitGradeWritesToAdminAndTeacher() {
        for (String role : List.of("ADMIN", "TEACHER", "COUNSELOR", "STUDENT")) {
            var user = user(role);
            var snapshot = new QueryScopeGuard.Snapshot(user, List.of("CLASS:11", "COURSE:21", "SELF_CLASS:11"));
            when(guard.open(user)).thenReturn(snapshot);
            var explanation = service.explain(user);
            assertThat(explanation.role()).isEqualTo(role);
            assertThat(explanation.directoryScopeAvailable()).isTrue();
            assertThat(explanation.gradeScopeAvailable()).isTrue();
            assertThat(explanation.writeOperationsEnabled()).isEqualTo(List.of("ADMIN", "TEACHER").contains(role));
            assertThat(explanation.adminWriteOperationsEnabled()).isEqualTo("ADMIN".equals(role));
            assertThat(explanation.passwordExpandsPermissions()).isFalse();
            assertThat(explanation.classRankingAllowed()).isEqualTo(!"TEACHER".equals(role));
            assertThat(explanation.unavailableTargetMessage()).isEqualTo("该对象不存在或不在你的可访问范围");
            verify(guard).finish(snapshot);
        }
    }

    @Test
    void teacherWithoutCoursesCanStillUseAssignedClassDirectory() {
        var teacher = user("TEACHER");
        when(guard.open(teacher)).thenReturn(new QueryScopeGuard.Snapshot(teacher, List.of("CLASS:11")));
        var explanation = service.explain(teacher);
        assertThat(explanation.directoryScopeAvailable()).isTrue();
        assertThat(explanation.gradeScopeAvailable()).isFalse();
        assertThat(explanation.scopeRule()).contains("交集");
        assertThat(explanation.scopeNotice()).contains("暂无成绩查询范围");
    }

    @Test
    void emptyAssignmentsAreExplainedWithoutExposingHiddenTargets() {
        var counselor = user("COUNSELOR");
        when(guard.open(counselor)).thenReturn(new QueryScopeGuard.Snapshot(counselor, List.of()));
        var explanation = service.explain(counselor);
        assertThat(explanation.directoryScopeAvailable()).isFalse();
        assertThat(explanation.gradeScopeAvailable()).isFalse();
        assertThat(explanation.scopeNotice()).contains("暂无可查询范围");
    }

    @Test
    void scopeChangeWhileExplainingDoesNotReturnStaleRuleState() {
        var teacher = user("TEACHER");
        var snapshot = new QueryScopeGuard.Snapshot(teacher, List.of());
        when(guard.open(teacher)).thenReturn(snapshot);
        doThrow(new ApiException(HttpStatus.CONFLICT, "AI_SCOPE_CHANGED", "synthetic")).when(guard).finish(snapshot);
        assertThat(assertThrows(ApiException.class, () -> service.explain(teacher)).code()).isEqualTo("AI_SCOPE_CHANGED");
    }

    private static CurrentUser user(String role) {
        return new CurrentUser(7, "synthetic", "Synthetic", role, 0, "STUDENT".equals(role) ? 41L : null);
    }
}
