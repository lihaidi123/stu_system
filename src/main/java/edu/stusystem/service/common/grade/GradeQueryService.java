package edu.stusystem.service.common.grade;
import edu.stusystem.common.ApiException;
import edu.stusystem.mapper.grade.GradeReadMapper;
import edu.stusystem.common.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Service
public class GradeQueryService {
    private final GradeReadMapper gradeReads;
    private final GradeAnalyticsService analytics;

    public GradeQueryService(GradeReadMapper gradeReads, GradeAnalyticsService analytics) {
        this.gradeReads = gradeReads;
        this.analytics = analytics;
    }

    public List<Map<String, Object>> grades(CurrentUser user, Long studentId, Long termId) {
        return grades(user, studentId, termId, null, null, null, null, null);
    }

    public List<Map<String, Object>> grades(CurrentUser user, Long studentId, Long termId, Long classId,
                                            Long courseId, BigDecimal scoreMin, BigDecimal scoreMax, String keyword) {
        GradeReadMapper.GradeFilter query = gradeQuery(user, studentId, termId, classId, courseId, scoreMin, scoreMax, keyword);
        return query.studentMissing() ? List.of() : execute(query, null, null);
    }

    public Map<String, Object> gradePageForStudent(CurrentUser user, Long termId, int page, int pageSize) {
        validatePage(page, pageSize);
        GradeReadMapper.GradeFilter query = gradeQuery(user, user.studentId(), termId, null, null, null, null, null);
        if (query.studentMissing()) return pageResult(List.of(), 0, page, pageSize);
        Long total = count(query);
        return pageResult(execute(query, pageSize, (long) (page - 1) * pageSize), total == null ? 0 : total, page, pageSize);
    }

    public Map<String, Object> gradePage(CurrentUser user, Long studentId, Long termId, Long classId, Long courseId,
                                         BigDecimal scoreMin, BigDecimal scoreMax, String keyword, int page, int pageSize) {
        validatePage(page, pageSize);
        GradeReadMapper.GradeFilter query = gradeQuery(user, studentId, termId, classId, courseId, scoreMin, scoreMax, keyword);
        if (query.studentMissing()) return pageResult(List.of(), 0, page, pageSize);
        Long total = count(query);
        return pageResult(execute(query, pageSize, (long) (page - 1) * pageSize), total == null ? 0 : total, page, pageSize);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public long visibleGradeCount(CurrentUser user, Long studentId, Long termId, Long classId, Long courseId) {
        var query = gradeQuery(user, studentId, termId, classId, courseId, null, null, null);
        if (query.studentMissing()) return 0;
        if (query.studentId() != null) {
            long currentClass = gradeReads.lockStudentClassForUpdate(query.studentId());
            gradeReads.lockClassForUpdate(currentClass);
        } else {
            lockAnalyticsClasses(user, classId);
        }
        Long total = count(query);
        return total == null ? 0 : total;
    }

    public List<Map<String, Object>> gradeExportRows(CurrentUser user, Long studentId, Long termId, Long classId,
                                                      Long courseId, BigDecimal scoreMin, BigDecimal scoreMax, String keyword) {
        if (user == null || !List.of("ADMIN", "TEACHER").contains(user.role())) throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_REQUIRED", "仅管理员或教师可导出成绩");
        GradeReadMapper.GradeFilter query = gradeQuery(user, studentId, termId, classId, courseId, scoreMin, scoreMax, keyword);
        if (query.studentMissing()) return List.of();
        Long total = count(query);
        if (total != null && total > 10_000) throw new ApiException(HttpStatus.BAD_REQUEST, "EXPORT_TOO_MANY_ROWS", "筛选结果超过单个 XLSX 文件的行数限制，请缩小筛选范围");
        return execute(query, 10_001, 0L);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<Map<String, Object>> summary(CurrentUser user, Long studentId, Long termId, Long courseId) {
        if ("STUDENT".equals(user.role())) studentId = user.studentId();
        if (studentId == null) throw new ApiException(HttpStatus.BAD_REQUEST, "STUDENT_REQUIRED", "缺少学生身份");
        long scopedStudent = studentId;
        Long classId;
        try {
            classId = gradeReads.lockStudentClassForUpdate(scopedStudent);
        } catch (EmptyResultDataAccessException missingStudent) {
            if ("ADMIN".equals(user.role())) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "学生不存在");
            throw new ApiException(HttpStatus.FORBIDDEN, "SCOPE_DENIED", "无权查看该学生统计");
        }
        gradeReads.lockClassForUpdate(classId);
        if (!"ADMIN".equals(user.role()) && !"STUDENT".equals(user.role())) {
            if (!gradeReads.hasStaffClassGrant(user.id(), classId)) throw new ApiException(HttpStatus.FORBIDDEN, "SCOPE_DENIED", "无权查看该学生统计");
        }
        var rows = grades(user, scopedStudent, termId, null, courseId, null, null, null);
        var grouped = new java.util.TreeMap<String, List<Map<String, Object>>>();
        for (var row : rows) grouped.computeIfAbsent((String) row.get("term_id"), ignored -> new java.util.ArrayList<>()).add(row);
        if (termId != null && grouped.isEmpty()) grouped.put(Long.toString(termId), List.of());
        var result = new java.util.ArrayList<Map<String, Object>>();
        grouped.forEach((term, items) -> {
            var metrics = GradeMetrics.summarize(items.stream().map(GradeQueryService::fact).toList());
            var item = new java.util.LinkedHashMap<String, Object>();
            item.put("studentId", Long.toString(scopedStudent)); item.put("termId", term);
            item.put("recordCount", metrics.recordCount()); item.put("distinctCourseCount", metrics.distinctCourseCount());
            item.put("totalScore", metrics.totalScore()); item.put("arithmeticAverage", metrics.arithmeticAverage());
            item.put("weightedAverage", metrics.weightedAverage()); item.put("gpa", metrics.gpa());
            item.put("totalCredits", metrics.totalCredits()); item.put("passedCredits", metrics.passedCredits());
            Object rank = null;
            if (!"TEACHER".equals(user.role()) && courseId == null) rank = gradeReads.classRank(scopedStudent, classId, Long.parseLong(term));
            item.put("classRank", rank); result.add(item);
        });
        return result;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> studentGradeDetail(CurrentUser user, Long studentId, Long termId, Long courseId) {
        if ("STUDENT".equals(user.role())) studentId = user.studentId();
        if (studentId == null) throw new ApiException(HttpStatus.BAD_REQUEST, "STUDENT_REQUIRED", "缺少学生身份");
        return Map.of("records", grades(user, studentId, termId, null, courseId, null, null, null),
                "summaries", summary(user, studentId, termId, courseId));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> analyticsOverview(CurrentUser user, Long termId, Long classId, Long courseId) {
        lockAnalyticsClasses(user, classId);
        var rows = grades(user, null, termId, classId, courseId, null, null, null);
        var termOrder = gradeReads.termOrder();
        return analytics.overview(rows, termOrder);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> boundedAnalyticsOverview(CurrentUser user, Long termId, Long classId, Long courseId, int maxRows) {
        return boundedAnalyticsOverview(user, null, termId, classId, courseId, maxRows);
    }

    public Map<String, Object> boundedAnalyticsOverview(CurrentUser user, Long studentId, Long termId, Long classId,
                                                        Long courseId, int maxRows) {
        if (maxRows < 1 || maxRows > 10_000) throw new ApiException(HttpStatus.BAD_REQUEST, "AI_LIMIT_EXCEEDED", "统计查询上限无效");
        lockAnalyticsClasses(user, classId);
        var filter = gradeQuery(user, studentId, termId, classId, courseId, null, null, null);
        var rows = filter.studentMissing() ? List.<Map<String, Object>>of() : execute(filter, maxRows + 1, 0L);
        if (rows.size() > maxRows) throw new ApiException(HttpStatus.BAD_REQUEST, "AI_LIMIT_EXCEEDED", "数据量超过查询上限，请缩小筛选范围");
        var result = analytics.overview(rows, gradeReads.termOrder());
        if (!"STUDENT".equals(user.role())) {
            result.put("classes", gradeReads.scopedClassAnalytics(filter, 9));
        } else {
            result.put("classes", List.of());
        }
        return result;
    }

    public List<Map<String, Object>> rankings(CurrentUser user, long classId, long termId) {
        return rankings(user, classId, List.of(termId));
    }

    public List<Map<String, Object>> allTermRankings(CurrentUser user, long classId) {
        return rankings(user, classId, null);
    }

    private List<Map<String, Object>> rankings(CurrentUser user, long classId, List<Long> termIds) {
        requireRankingAccess(user, classId);
        return gradeReads.scopedRankings(new GradeReadMapper.RankingFilter(user.role(), user.id(),
                user.studentId(), classId, termIds == null ? null : termIds.getFirst()), null);
    }

    public List<Map<String, Object>> boundedRankings(CurrentUser user, long classId, Long termId, int maxRows) {
        if (maxRows < 1 || maxRows > 10_000) throw new ApiException(HttpStatus.BAD_REQUEST, "AI_LIMIT_EXCEEDED", "排名查询上限无效");
        requireRankingAccess(user, classId);
        var rows = gradeReads.scopedRankings(new GradeReadMapper.RankingFilter(user.role(), user.id(),
                user.studentId(), classId, termId), maxRows + 1);
        if (rows.size() > maxRows) throw new ApiException(HttpStatus.BAD_REQUEST, "AI_LIMIT_EXCEEDED", "数据量超过查询上限，请缩小筛选范围");
        return rows;
    }

    private void requireRankingAccess(CurrentUser user, long classId) {
        if ("TEACHER".equals(user.role())) throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_REQUIRED", "教师不可查看班级完整排名");
        if ("COUNSELOR".equals(user.role())) {
            if (!gradeReads.hasStaffClassGrant(user.id(), classId)) throw new ApiException(HttpStatus.FORBIDDEN, "SCOPE_DENIED", "无权查看该班级排名");
        } else if ("STUDENT".equals(user.role())) {
            if (!gradeReads.isStudentInClass(user.studentId(), classId)) throw new ApiException(HttpStatus.FORBIDDEN, "SCOPE_DENIED", "无权查看该班级排名");
        } else if (!"ADMIN".equals(user.role())) throw new ApiException(HttpStatus.FORBIDDEN, "SCOPE_DENIED", "无权查看班级排名");
    }

    private void lockAnalyticsClasses(CurrentUser user, Long requestedClass) {
        if ("STUDENT".equals(user.role())) return;
        List<Long> classes;
        if ("ADMIN".equals(user.role())) classes = gradeReads.adminClassIds(requestedClass);
        else if ("COUNSELOR".equals(user.role()) || "TEACHER".equals(user.role())) classes = requestedClass == null
                ? gradeReads.staffClassIds(user.id(), null)
                : gradeReads.staffClassIds(user.id(), requestedClass);
        else classes = List.of();
        classes.stream().distinct().sorted().forEach(gradeReads::lockClassForUpdate);
    }

    private GradeReadMapper.GradeFilter gradeQuery(CurrentUser user, Long requestedStudent, Long termId, Long classId, Long courseId,
                                                   BigDecimal scoreMin, BigDecimal scoreMax, String keyword) {
        if ((scoreMin != null && (scoreMin.signum() < 0 || scoreMin.compareTo(BigDecimal.valueOf(100)) > 0))
                || (scoreMax != null && (scoreMax.signum() < 0 || scoreMax.compareTo(BigDecimal.valueOf(100)) > 0))
                || (scoreMin != null && scoreMax != null && scoreMin.compareTo(scoreMax) > 0)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SCORE_RANGE", "成绩范围必须位于0到100且最小值不大于最大值");
        if ("STUDENT".equals(user.role())) requestedStudent = user.studentId();
        boolean studentMissing = "STUDENT".equals(user.role()) && requestedStudent == null;
        return new GradeReadMapper.GradeFilter(user.role(), user.id(), requestedStudent, termId, classId, courseId,
                scoreMin, scoreMax, keyword, studentMissing);
    }

    private List<Map<String, Object>> execute(GradeReadMapper.GradeFilter query, Integer limit, Long offset) {
        return gradeReads.findGrades(query, limit, offset);
    }

    private Long count(GradeReadMapper.GradeFilter query) {
        return gradeReads.countGrades(query);
    }

    private static GradeMetrics.Fact fact(Map<String, Object> row) {
        return new GradeMetrics.Fact(Long.parseLong((String) row.get("student_id")), Long.parseLong((String) row.get("course_id")), Long.parseLong((String) row.get("term_id")),
                (BigDecimal) row.get("score_value"), (BigDecimal) row.get("grade_point"), (BigDecimal) row.get("credits_snapshot"), (String) row.get("assessment_type"));
    }

    private static void validatePage(int page, int pageSize) {
        if (page < 1 || pageSize < 1 || pageSize > 100) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "page 必须大于0，pageSize 必须在1到100之间");
    }

    private static Map<String, Object> pageResult(List<?> items, long total, int page, int pageSize) {
        return Map.of("items", items, "total", total, "page", page, "pageSize", pageSize);
    }

}
