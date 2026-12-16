package edu.stusystem.mapper.derived;
import org.apache.ibatis.annotations.*; import java.math.BigDecimal; import java.util.List;
@Mapper public interface DerivedPlusMapper {
 @Select("SELECT id FROM student_profile ORDER BY id") List<Long> findStudentIds(); @Select("SELECT id FROM academic_class ORDER BY id") List<Long> findClassIds(); @Select("SELECT id FROM academic_term ORDER BY academic_year,term_order") List<Long> findTermIds();
 @Select("SELECT id FROM student_profile WHERE id=#{id} FOR UPDATE") Long lockStudent(long id); @Select("SELECT id FROM academic_class WHERE id=#{id} FOR UPDATE") Long lockClass(long id);
 @Update("UPDATE academic_class SET student_count=(SELECT COUNT(*) FROM student_profile WHERE class_id=#{id}) WHERE id=#{id}") void synchronizeClassCensus(long id);
 @Select("SELECT score_value score,grade_point gradePoint,credits_snapshot creditsSnapshot,assessment_type assessmentType FROM grade_record WHERE student_id=#{studentId} AND term_id=#{termId}") List<DerivedDataMapper.GradeFact> findGradeFacts(long studentId,long termId);
 @Select("SELECT code FROM academic_term WHERE id=#{id}") String findTermCode(long id);
 @Select("SELECT score_value score,grade_point gradePoint,credits_snapshot creditsSnapshot,assessment_type assessmentType FROM grade_record WHERE student_id=#{id}") List<DerivedDataMapper.GradeFact> findAllGradeFacts(long id);
 @Delete("DELETE FROM student_term_summary WHERE student_id=#{studentId} AND term_id=#{termId}") void deleteStudentTermSummary(long studentId,long termId);
 @Delete("DELETE FROM student_term_summary WHERE student_id=#{id} AND scope_key='ALL'") void deleteAllScopeStudentTermSummary(long id);
 @Delete("DELETE FROM student_term_summary") void deleteAllStudentTermSummaries();
 @Insert("INSERT INTO student_term_summary(student_id,scope_key,term_id,record_count,total_score,weight_sum,weighted_average,gpa,total_credits,passed_credits) VALUES(#{studentId},#{scopeKey},#{termId},#{recordCount},#{totalScore},#{weightSum},#{weightedAverage},#{gpa},#{totalCredits},#{passedCredits}) ON DUPLICATE KEY UPDATE term_id=VALUES(term_id),record_count=VALUES(record_count),total_score=VALUES(total_score),weight_sum=VALUES(weight_sum),weighted_average=VALUES(weighted_average),gpa=VALUES(gpa),total_credits=VALUES(total_credits),passed_credits=VALUES(passed_credits),updated_at=CURRENT_TIMESTAMP(6)") void saveStudentTermSummary(DerivedDataMapper.StudentTermSummary s);
 @Delete("DELETE FROM class_term_ranking") void deleteAllClassTermRankings();
 @Select("SELECT s.id studentId,COALESCE(SUM(g.score_value*CASE WHEN g.assessment_type='EXAM' THEN g.credits_snapshot ELSE g.credits_snapshot/2 END),0) weightedTotal,COALESCE(SUM(CASE WHEN g.assessment_type='EXAM' THEN g.credits_snapshot ELSE g.credits_snapshot/2 END),0) weightSum FROM student_profile s LEFT JOIN grade_record g ON g.student_id=s.id AND g.term_id=#{termId} WHERE s.class_id=#{classId} GROUP BY s.id") List<DerivedDataMapper.RankingCandidate> findRankingCandidates(long classId,long termId);
 @Delete("DELETE FROM class_term_ranking WHERE class_id=#{classId} AND term_id=#{termId}") void deleteClassTermRankings(long classId,long termId);
 @Insert("INSERT INTO class_term_ranking(student_id,class_id,term_id,weighted_total,weight_sum,competition_rank) VALUES(#{studentId},#{classId},#{termId},#{weightedTotal},#{weightSum},#{rank})") void insertClassTermRanking(long studentId,long classId,long termId,BigDecimal weightedTotal,BigDecimal weightSum,int rank);
}
