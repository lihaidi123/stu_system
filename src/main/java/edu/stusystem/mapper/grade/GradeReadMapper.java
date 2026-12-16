package edu.stusystem.mapper.grade;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface GradeReadMapper {
    record GradeFilter(String role, long accountId, Long studentId, Long termId, Long classId,
                       Long courseId, BigDecimal scoreMin, BigDecimal scoreMax, String keyword,
                       boolean studentMissing) { }
    record RankingFilter(String role, long accountId, Long studentId, long classId, Long termId) { }

    Long countGrades(GradeFilter filter);
    List<Map<String, Object>> findGrades(GradeFilter filter, Integer limit, Long offset);
    Long lockStudentClassForUpdate(long studentId);
    void lockClassForUpdate(long classId);
    boolean hasStaffClassGrant(long accountId, long classId);
    boolean isStudentInClass(long studentId, long classId);
    Integer classRank(long studentId, long classId, long termId);
    List<Map<String, Object>> termOrder();
    List<Long> adminClassIds(Long requestedClassId);
    List<Long> staffClassIds(long accountId, Long requestedClassId);
    List<Map<String, Object>> scopedRankings(RankingFilter filter, Integer limit);
    List<Map<String, Object>> scopedClassAnalytics(GradeFilter filter, Integer limit);
}
