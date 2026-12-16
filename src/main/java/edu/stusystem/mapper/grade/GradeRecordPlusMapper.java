package edu.stusystem.mapper.grade;
import edu.stusystem.entity.grade.*; import org.apache.ibatis.annotations.*; import java.math.BigDecimal; import java.util.*;
@Mapper public interface GradeRecordPlusMapper {
 @Select("SELECT id FROM iam_account WHERE id=#{id} AND role='TEACHER' AND status='ACTIVE' AND deleted_at IS NULL FOR UPDATE") Long lockActiveTeacherAccount(long id);
 @Select("SELECT class_id FROM student_profile WHERE id=#{id}") long classIdForStudent(long id);
 @Select("SELECT id FROM student_profile WHERE id=#{id} FOR UPDATE") Long lockStudent(long id);
 @Select("SELECT id FROM academic_class WHERE id=#{id} FOR UPDATE") Long lockClass(long id);
 @Select("SELECT id FROM course_catalog WHERE id=#{id}") Long courseExists(long id); @Select("SELECT default_credits FROM course_catalog WHERE id=#{id}") BigDecimal defaultCredits(long id); @Select("SELECT id FROM academic_term WHERE id=#{id}") Long termExists(long id);
 @Select("SELECT COUNT(*)>0 FROM teacher_course_scope tc JOIN staff_class_scope sc ON sc.staff_account_id=tc.teacher_account_id JOIN student_profile s ON s.class_id=sc.class_id WHERE tc.teacher_account_id=#{teacher} AND tc.course_id=#{course} AND s.id=#{student}") boolean hasScope(@Param("teacher") long teacher,@Param("student") long student,@Param("course") long course);
 @Select("SELECT COUNT(*)>0 FROM grade_record WHERE student_id=#{student} AND course_id=#{course} AND term_id=#{term}") boolean existsKey(@Param("student") long student,@Param("course") long course,@Param("term") long term);
 @Insert("INSERT INTO grade_record(student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by) VALUES(#{g.studentId},#{g.courseId},#{g.termId},#{g.creditsSnapshot},#{g.assessmentType},#{g.score},#{g.gradePoint},#{createdBy})") int insert(@Param("g") GradeRecordWrite grade,@Param("createdBy") long createdBy);
 @Update("UPDATE grade_record SET student_id=#{g.studentId},course_id=#{g.courseId},term_id=#{g.termId},credits_snapshot=#{g.creditsSnapshot},assessment_type=#{g.assessmentType},score_value=#{g.score},grade_point=#{g.gradePoint},version=version+1 WHERE id=#{id} AND version=#{version}") int update(@Param("id") long id,@Param("version") long version,@Param("g") GradeRecordWrite grade);
 @Delete("DELETE FROM grade_record WHERE id=#{id} AND version=#{version}") int delete(@Param("id") long id,@Param("version") long version);
 @Select("SELECT id,student_id studentId,course_id courseId,term_id termId,credits_snapshot creditsSnapshot,assessment_type assessmentType,score_value score,grade_point gradePoint,version FROM grade_record WHERE id=#{id} FOR UPDATE") GradeRecord findForUpdate(long id);
 @Select("SELECT id FROM student_profile WHERE student_no=#{x}") Long studentId(String x); @Select("SELECT id FROM course_catalog WHERE name=#{x}") Long courseId(String x); @Select("SELECT id FROM academic_term WHERE code=#{x}") Long termId(String x);
}
