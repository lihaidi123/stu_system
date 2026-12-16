package edu.stusystem.mapper.derived;

import java.math.BigDecimal;
import java.util.List;

public interface DerivedDataMapper {
    List<Long> findStudentIds();
    List<Long> findClassIds();
    List<Long> findTermIds();
    void lockStudent(long studentId);
    void lockClass(long classId);
    void synchronizeClassCensus(long classId);
    List<GradeFact> findGradeFacts(long studentId, long termId);
    String findTermCode(long termId);
    List<GradeFact> findAllGradeFacts(long studentId);
    void deleteStudentTermSummary(long studentId, long termId);
    void deleteAllScopeStudentTermSummary(long studentId);
    void deleteAllStudentTermSummaries();
    void saveStudentTermSummary(StudentTermSummary summary);
    void deleteAllClassTermRankings();
    List<RankingCandidate> findRankingCandidates(long classId, long termId);
    void deleteClassTermRankings(long classId, long termId);
    void insertClassTermRanking(long studentId, long classId, long termId,
                                BigDecimal weightedTotal, BigDecimal weightSum, int rank);

    record GradeFact(BigDecimal score, BigDecimal gradePoint, BigDecimal creditsSnapshot,
                     String assessmentType) { }

    record RankingCandidate(long studentId, BigDecimal weightedTotal, BigDecimal weightSum) { }

    record StudentTermSummary(long studentId, String scopeKey, Long termId, int recordCount, BigDecimal totalScore,
                              BigDecimal weightSum, BigDecimal weightedAverage, BigDecimal gpa,
                              BigDecimal totalCredits, BigDecimal passedCredits) { }
}
