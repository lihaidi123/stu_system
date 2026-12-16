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

class BoundedAnalyticsQueryTest {
    private final GradeReadMapper mapper = mock(GradeReadMapper.class);
    private final GradeAnalyticsService analytics = mock(GradeAnalyticsService.class);
    private final GradeQueryService queries = new GradeQueryService(mapper, analytics);

    @Test
    void aggregateFactFetchHasSqlLimitEvenIfPreCountCouldMissANewClass() {
        var admin = new CurrentUser(1, "synthetic", "Admin", "ADMIN", 0, null);
        when(mapper.findGrades(any(), eq(10001), eq(0L)))
                .thenReturn(Collections.nCopies(10001, Map.of("id", "synthetic")));
        assertThat(assertThrows(ApiException.class, () -> queries.boundedAnalyticsOverview(admin, null, null, null, 10000)).code())
                .isEqualTo("AI_LIMIT_EXCEEDED");
        verify(mapper).findGrades(any(), eq(10001), eq(0L));
        verifyNoInteractions(analytics);
    }

    @Test
    void boundedAnalyticsStillAppliesStudentSelfFilter() {
        var student = new CurrentUser(4, "synthetic", "Student", "STUDENT", 0, 41L);
        queries.boundedAnalyticsOverview(student, 31L, null, null, 10000);
        verify(mapper).findGrades(new GradeReadMapper.GradeFilter("STUDENT", 4, 41L, 31L, null,
                null, null, null, null, false), 10001, 0L);
        verify(analytics).overview(List.of(), List.of());
    }
}
