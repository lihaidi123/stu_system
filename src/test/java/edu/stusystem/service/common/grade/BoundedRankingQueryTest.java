package edu.stusystem.service.common.grade;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.mapper.grade.GradeReadMapper;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BoundedRankingQueryTest {
    private final GradeReadMapper mapper = mock(GradeReadMapper.class);
    private final GradeQueryService queries = new GradeQueryService(mapper, new GradeAnalyticsService());

    @Test
    void studentConstraintAndLimitPlusOneArePassedToSqlForAllTermRanking() {
        var student = new CurrentUser(4, "synthetic", "Student", "STUDENT", 0, 41L);
        when(mapper.isStudentInClass(41, 11)).thenReturn(true);
        var filter = new GradeReadMapper.RankingFilter("STUDENT", 4, 41L, 11, null);
        when(mapper.scopedRankings(filter, 10001)).thenReturn(List.of(Map.of("student_id", "41")));
        assertThat(queries.boundedRankings(student, 11, null, 10000)).hasSize(1);
        verify(mapper).scopedRankings(filter, 10001);
    }

    @Test
    void oversizedBoundedResultIsRejectedRatherThanSilentlyTruncated() {
        var admin = new CurrentUser(1, "synthetic", "Admin", "ADMIN", 0, null);
        when(mapper.scopedRankings(any(), eq(10001)))
                .thenReturn(Collections.nCopies(10001, Map.of("student_id", "41")));
        assertThat(assertThrows(ApiException.class, () -> queries.boundedRankings(admin, 11, 31L, 10000)).code())
                .isEqualTo("AI_LIMIT_EXCEEDED");
    }

    @Test
    void legacyStudentRankingAlsoUsesSqlSelfPredicate() {
        var student = new CurrentUser(4, "synthetic", "Student", "STUDENT", 0, 41L);
        when(mapper.isStudentInClass(41, 11)).thenReturn(true);
        queries.rankings(student, 11, 31);
        verify(mapper).scopedRankings(new GradeReadMapper.RankingFilter("STUDENT", 4, 41L, 11, 31L), null);
    }
}
