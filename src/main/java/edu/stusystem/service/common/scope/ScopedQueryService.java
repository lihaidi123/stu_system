package edu.stusystem.service.common.scope;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.scope.ScopeResource;
import edu.stusystem.mapper.scope.ScopeQueryMapper;
import edu.stusystem.service.common.grade.GradeQueryService;
import edu.stusystem.service.student.StudentQueryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Strict application query boundary for assistant use cases, not a model tool or HTTP endpoint. */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class ScopedQueryService {
    private static final long FACT_LIMIT = 10_000;
    private final QueryScopeGuard guard;
    private final ScopeQueryMapper scope;
    private final GradeQueryService grades;
    private final StudentQueryService students;

    public ScopedQueryService(QueryScopeGuard guard, ScopeQueryMapper scope, GradeQueryService grades, StudentQueryService students) {
        this.guard = guard;
        this.scope = scope;
        this.grades = grades;
        this.students = students;
    }

    public Map<String, Object> students(CurrentUser actor, Long classId, String keyword, int page, int pageSize) {
        bounds(page, pageSize, keyword);
        return query(actor, null, null, classId, null, user -> {
            var result = students.students(user, page, pageSize, keyword, classId);
            checkStudents(user, rows(result.get("items")), "id");
            return result;
        });
    }

    public Map<String, Object> grades(CurrentUser actor, Long student, Long term, Long classId, Long course, int page, int pageSize) {
        bounds(page, pageSize, null);
        return query(actor, student, term, classId, course, user -> {
            var result = grades.gradePage(user, student, term, classId, course, null, null, null, page, pageSize);
            checkGrades(user, rows(result.get("items")));
            return result;
        });
    }

    public Map<String, Object> studentDetail(CurrentUser actor, Long student, Long term, Long course) {
        return query(actor, student, term, null, course, user -> {
            Long target = student == null && "STUDENT".equals(user.role()) ? user.studentId() : student;
            if (target == null) throw QueryScopeGuard.unavailable();
            guard.requireVisible(user, ScopeResource.STUDENT, target);
            limit(grades.visibleGradeCount(user, target, term, null, course));
            var result = grades.studentGradeDetail(user, target, term, course);
            checkGrades(user, rows(result.get("records")));
            return result;
        });
    }

    public Map<String, Object> overview(CurrentUser actor, Long term, Long classId, Long course) {
        return overview(actor, null, term, classId, course);
    }

    public Map<String, Object> overview(CurrentUser actor, Long student, Long term, Long classId, Long course) {
        return query(actor, student, term, classId, course, user -> {
            return grades.boundedAnalyticsOverview(user, student, term, classId, course, (int) FACT_LIMIT);
        });
    }

    public List<Map<String, Object>> rankings(CurrentUser actor, long classId, Long term) {
        return query(actor, null, term, classId, null, user -> {
            if ("TEACHER".equals(user.role())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "AI_OPERATION_DENIED", "当前角色无权执行该操作");
            }
            var result = grades.boundedRankings(user, classId, term, (int) FACT_LIMIT);
            checkStudents(user, result, "student_id");
            return result;
        });
    }

    public Map<String, Object> options(CurrentUser actor, ScopeResource resource, String keyword, int page, int pageSize) {
        bounds(page, pageSize, keyword);
        if (resource == null) throw new ApiException(HttpStatus.BAD_REQUEST, "AI_INVALID_RESOURCE", "请选择有效的选项类型");
        return query(actor, null, null, null, null, user -> {
            long total = scope.countOptions(user, resource, keyword);
            var items = scope.findOptions(user, resource, keyword, pageSize, (long) (page - 1) * pageSize);
            for (var item : items) guard.requireVisible(user, resource, Long.valueOf(item.get("id").toString()));
            return Map.of("items", items, "total", total, "page", page, "pageSize", pageSize);
        });
    }

    public Map<String, Object> describeVisibleOption(CurrentUser actor, ScopeResource resource, long id) {
        if (resource == null) throw new ApiException(HttpStatus.BAD_REQUEST, "AI_INVALID_RESOURCE", "请选择有效的选项类型");
        var snapshot = guard.open(actor);
        var user = snapshot.user();
        guard.requireVisible(user, resource, id);
        var result = scope.findOptionById(user, resource, id).orElseThrow(QueryScopeGuard::unavailable);
        guard.finish(snapshot);
        guard.requireVisible(user, resource, id);
        return result;
    }

    private <T> T query(CurrentUser actor, Long student, Long term, Long classId, Long course, Function<CurrentUser, T> read) {
        var snapshot = guard.open(actor);
        var user = snapshot.user();
        guard.requireTargets(user, student, term, classId, course);
        T result = read.apply(user);
        guard.finish(snapshot);
        guard.requireTargets(user, student, term, classId, course);
        return result;
    }

    private void checkGrades(CurrentUser user, List<Map<String, Object>> rows) {
        checkStudents(user, rows, "student_id");
        rows.stream().map(row -> Long.valueOf(row.get("course_id").toString())).distinct()
                .forEach(id -> guard.requireVisible(user, ScopeResource.COURSE, id));
    }
    private void checkStudents(CurrentUser user, List<Map<String, Object>> rows, String idKey) {
        rows.stream().map(row -> Long.valueOf(row.get(idKey).toString())).distinct()
                .forEach(id -> guard.requireVisible(user, ScopeResource.STUDENT, id));
    }
    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> rows(Object items) { return (List<Map<String, Object>>) items; }
    private static void limit(long count) {
        if (count > FACT_LIMIT) throw new ApiException(HttpStatus.BAD_REQUEST, "AI_LIMIT_EXCEEDED", "数据量超过查询上限，请缩小筛选范围");
    }
    private static void bounds(int page, int pageSize, String keyword) {
        if (page < 1 || pageSize < 1 || pageSize > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "page 必须大于0，pageSize 必须在1到100之间");
        }
        if (keyword != null && keyword.length() > 200) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AI_LIMIT_EXCEEDED", "查询关键词过长");
        }
    }
}
