package edu.stusystem.service.common.scope;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.scope.ScopeResource;
import edu.stusystem.mapper.scope.ScopeQueryMapper;
import edu.stusystem.service.common.grade.GradeQueryService;
import edu.stusystem.service.common.identity.IdentityService;
import edu.stusystem.service.student.StudentQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ScopedQueryServiceTest {
    private static final CurrentUser TEACHER = new CurrentUser(7, "synthetic", "Teacher", "TEACHER", 2, null);
    private final IdentityService identity = mock(IdentityService.class);
    private final ScopeQueryMapper scope = mock(ScopeQueryMapper.class);
    private final GradeQueryService grades = mock(GradeQueryService.class);
    private final StudentQueryService students = mock(StudentQueryService.class);
    private final ScopedQueryService queries = new ScopedQueryService(new QueryScopeGuard(identity, scope), scope, grades, students);

    @BeforeEach
    void visibleScope() {
        when(identity.currentUser(TEACHER.id())).thenReturn(TEACHER);
        when(scope.visibleTarget(any(), any(), anyLong())).thenReturn(true);
        when(scope.scopeKeys(any())).thenReturn(List.of("CLASS:11", "COURSE:21"));
        when(grades.gradePage(any(), any(), any(), any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(Map.of("items", List.of(), "total", 0));
    }

    @Test
    void invisibleOrUnknownTargetsHaveSameResponseBeforeDomainRead() {
        for (long id : new long[]{41, 9999, -1}) {
            when(scope.visibleTarget(TEACHER, ScopeResource.STUDENT, id)).thenReturn(false);
            var error = assertThrows(ApiException.class, () -> queries.grades(TEACHER, id, null, null, null, 1, 20));
            assertThat(error.code()).isEqualTo("AI_TARGET_UNAVAILABLE");
            assertThat(error.status().value()).isEqualTo(404);
            assertThat(error.getMessage()).isEqualTo("该对象不存在或不在你的可访问范围");
        }
        verifyNoInteractions(grades);
    }

    @Test
    void studentExplicitOtherIdIsNotReplacedWithOwnId() {
        var student = new CurrentUser(8, "synthetic", "Student", "STUDENT", 2, 41L);
        when(identity.currentUser(8)).thenReturn(student);
        when(scope.visibleTarget(student, ScopeResource.STUDENT, 42)).thenReturn(false);
        assertThrows(ApiException.class, () -> queries.studentDetail(student, 42L, null, null));
        verifyNoInteractions(grades);
    }

    @Test
    void staleIdentityNeverReachesScopeOrDomainQueries() {
        when(identity.currentUser(7)).thenReturn(new CurrentUser(7, "synthetic", "Teacher", "TEACHER", 3, null));
        var error = assertThrows(ApiException.class, () -> queries.grades(TEACHER, null, null, null, null, 1, 20));
        assertThat(error.status().value()).isEqualTo(401);
        verifyNoInteractions(scope, grades);
    }

    @Test
    void grantChangeDuringQueryDiscardsResult() {
        when(scope.scopeKeys(TEACHER)).thenReturn(List.of("CLASS:11", "COURSE:21"), List.of());
        var error = assertThrows(ApiException.class, () -> queries.grades(TEACHER, null, null, null, null, 1, 20));
        assertThat(error.code()).isEqualTo("AI_SCOPE_CHANGED");
    }

    @Test
    void credentialVersionChangeBeforeReturnDiscardsResult() {
        when(identity.currentUser(7)).thenReturn(TEACHER,
                new CurrentUser(7, "synthetic", "Teacher", "TEACHER", 3, null));
        assertThat(assertThrows(ApiException.class,
                () -> queries.grades(TEACHER, null, null, null, null, 1, 20)).status().value()).isEqualTo(401);
    }

    @Test
    void identityDatabaseFailureHasNoFallback() {
        when(identity.currentUser(7)).thenThrow(new DataAccessResourceFailureException("synthetic outage"));
        var error = assertThrows(ApiException.class, () -> queries.options(TEACHER, ScopeResource.CLASS, null, 1, 20));
        assertThat(error.code()).isEqualTo("AUTH_STATE_UNAVAILABLE");
        verifyNoInteractions(scope, grades, students);
    }

    @Test
    void teacherRankingIsDeniedWithoutDomainCall() {
        assertThat(assertThrows(ApiException.class, () -> queries.rankings(TEACHER, 11, 31L)).code())
                .isEqualTo("AI_OPERATION_DENIED");
        verifyNoInteractions(grades);
    }

    @Test
    void scopeDatabaseFailureBeforeReadHasNoFallback() {
        when(scope.scopeKeys(TEACHER)).thenThrow(new DataAccessResourceFailureException("synthetic outage"));
        assertThat(assertThrows(ApiException.class, () -> queries.overview(TEACHER, 31L, 11L, 21L)).code())
                .isEqualTo("AI_SCOPE_UNAVAILABLE");
        verifyNoInteractions(grades);
    }

    @Test
    void aReturnedStudentMovedOutOfScopeIsNotReturned() {
        when(students.students(TEACHER, 1, 20, null, null))
                .thenReturn(Map.of("items", List.of(Map.of("id", "41")), "total", 1));
        when(scope.visibleTarget(TEACHER, ScopeResource.STUDENT, 41)).thenReturn(false);
        assertThat(assertThrows(ApiException.class, () -> queries.students(TEACHER, null, null, 1, 20)).code())
                .isEqualTo("AI_TARGET_UNAVAILABLE");
    }

    @Test
    void pageAndKeywordBoundsAreEnforcedBeforeDomainReads() {
        assertThrows(ApiException.class, () -> queries.grades(TEACHER, null, null, null, null, 1, 101));
        assertThrows(ApiException.class, () -> queries.students(TEACHER, null, "x".repeat(201), 1, 20));
        verifyNoInteractions(grades, students);
    }
}
