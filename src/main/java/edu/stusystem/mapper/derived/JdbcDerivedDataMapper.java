package edu.stusystem.mapper.derived;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
public class JdbcDerivedDataMapper implements DerivedDataMapper {
    private final JdbcTemplate jdbc;

    public JdbcDerivedDataMapper(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override public List<Long> findStudentIds() { return jdbc.queryForList("SELECT id FROM student_profile ORDER BY id", Long.class); }
    @Override public List<Long> findClassIds() { return jdbc.queryForList("SELECT id FROM academic_class ORDER BY id", Long.class); }
    @Override public List<Long> findTermIds() { return jdbc.queryForList("SELECT id FROM academic_term ORDER BY academic_year,term_order", Long.class); }
    @Override public void lockStudent(long studentId) { jdbc.queryForObject("SELECT id FROM student_profile WHERE id=? FOR UPDATE", Long.class, studentId); }
    @Override public void lockClass(long classId) { jdbc.queryForObject("SELECT id FROM academic_class WHERE id=? FOR UPDATE", Long.class, classId); }

    @Override
    public void synchronizeClassCensus(long classId) {
        jdbc.update("UPDATE academic_class SET student_count=(SELECT COUNT(*) FROM student_profile WHERE class_id=?) WHERE id=?", classId, classId);
    }

    @Override
    public List<GradeFact> findGradeFacts(long studentId, long termId) {
        return jdbc.query("SELECT score_value,grade_point,credits_snapshot,assessment_type FROM grade_record WHERE student_id=? AND term_id=?",
                (rs, rowNum) -> new GradeFact(rs.getBigDecimal("score_value"), rs.getBigDecimal("grade_point"),
                        rs.getBigDecimal("credits_snapshot"), rs.getString("assessment_type")), studentId, termId);
    }

    @Override public void deleteStudentTermSummary(long studentId, long termId) {
        jdbc.update("DELETE FROM student_term_summary WHERE student_id=? AND term_id=?", studentId, termId);
    }

    @Override
    public void saveStudentTermSummary(StudentTermSummary summary) {
        jdbc.update("INSERT INTO student_term_summary(student_id,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits) VALUES(?,?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE record_count=VALUES(record_count),total_score=VALUES(total_score),weight_sum=VALUES(weight_sum),weighted_average=VALUES(weighted_average),gpa=VALUES(gpa),total_credits=VALUES(total_credits),passed_credits=VALUES(passed_credits),updated_at=CURRENT_TIMESTAMP(6)",
                summary.studentId(), summary.termId(), summary.recordCount(), summary.totalScore(), summary.weightSum(),
                summary.weightedAverage(), summary.gpa(), summary.totalCredits(), summary.passedCredits());
    }

    @Override public void deleteAllClassTermRankings() { jdbc.update("DELETE FROM class_term_ranking"); }

    @Override
    public List<RankingCandidate> findRankingCandidates(long classId, long termId) {
        return jdbc.query("SELECT s.id,COALESCE(SUM(g.score_value*CASE WHEN g.assessment_type='EXAM' THEN g.credits_snapshot ELSE g.credits_snapshot/2 END),0) weighted_total,COALESCE(SUM(CASE WHEN g.assessment_type='EXAM' THEN g.credits_snapshot ELSE g.credits_snapshot/2 END),0) weight_sum FROM student_profile s LEFT JOIN grade_record g ON g.student_id=s.id AND g.term_id=? WHERE s.class_id=? GROUP BY s.id",
                (rs, rowNum) -> new RankingCandidate(rs.getLong("id"), rs.getBigDecimal("weighted_total"), rs.getBigDecimal("weight_sum")), termId, classId);
    }

    @Override public void deleteClassTermRankings(long classId, long termId) {
        jdbc.update("DELETE FROM class_term_ranking WHERE class_id=? AND term_id=?", classId, termId);
    }

    @Override
    public void insertClassTermRanking(long studentId, long classId, long termId,
                                       BigDecimal weightedTotal, BigDecimal weightSum, int rank) {
        jdbc.update("INSERT INTO class_term_ranking(student_id,class_id,term_id,weighted_total,weight_sum,competition_rank) VALUES(?,?,?,?,?,?)",
                studentId, classId, termId, weightedTotal, weightSum, rank);
    }
}
