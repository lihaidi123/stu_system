package edu.stusystem.mapper.student;
import edu.stusystem.entity.student.StudentProfile; import org.apache.ibatis.annotations.*; import java.util.*;
@Mapper public interface StudentProfilePlusMapper {
 String C="id,student_no studentNo,full_name fullName,gender,department_id departmentId,class_id classId,major,account_id accountId";
 @Select("SELECT "+C+" FROM student_profile WHERE id=#{id}") StudentProfile findById(long id);
 @Select("SELECT "+C+" FROM student_profile WHERE id=#{id} FOR UPDATE") StudentProfile findByIdForUpdate(long id);
 @Select("<script>SELECT "+C+" FROM student_profile WHERE id IN <foreach item='id' collection='ids' open='(' separator=',' close=')'>#{id}</foreach> ORDER BY id FOR UPDATE</script>") List<StudentProfile> findByIdsForUpdate(@Param("ids") List<Long> ids);
 @Select("SELECT "+C+" FROM student_profile WHERE account_id IS NULL ORDER BY id LIMIT #{limit} FOR UPDATE") List<StudentProfile> findUnboundForUpdate(int limit);
 @Select("SELECT "+C+" FROM student_profile WHERE student_no=#{no}") StudentProfile findByStudentNo(String no);
 @Select("<script>SELECT COUNT(*) FROM student_profile WHERE student_no=#{no}<if test='exceptId != null'> AND id&lt;&gt;#{exceptId}</if></script>") int countByStudentNo(String no,Long exceptId);
 @Select("SELECT department_id FROM academic_class WHERE id=#{id}") Long findClassDepartmentId(long id); @Select("SELECT id FROM academic_class WHERE id=#{id} FOR UPDATE") Long lockClass(long id);
 @Select("SELECT DISTINCT term_id FROM grade_record WHERE student_id=#{id} ORDER BY term_id") List<Long> findGradeTermIds(long id);
 @Insert("INSERT INTO student_profile(student_no,full_name,gender,department_id,class_id,major) VALUES(#{studentNo},#{fullName},#{gender},#{departmentId},#{classId},#{major})") void insert(StudentProfile p);
 @Update("UPDATE student_profile SET student_no=#{studentNo},full_name=#{fullName},gender=#{gender},department_id=#{departmentId},class_id=#{classId},major=#{major} WHERE id=#{id}") int update(StudentProfile p);
 @Update("UPDATE iam_account SET business_no=#{businessNo},real_name=#{realName},auth_version=auth_version+1 WHERE id=#{accountId} AND role='STUDENT'") int updateAccountIdentity(long accountId,String businessNo,String realName);
 @Update("UPDATE student_profile SET account_id=#{accountId} WHERE id=#{studentId}") int updateProfileAccount(long studentId,Long accountId); @Delete("DELETE FROM student_profile WHERE id=#{id}") int delete(long id); @Select("SELECT COUNT(*) FROM grade_record WHERE student_id=#{id}") int countGrades(long id);
 @Delete("DELETE FROM student_term_summary WHERE student_id=#{id}") int deleteDerivedSummary(long id); @Delete("DELETE FROM class_term_ranking WHERE student_id=#{id}") int deleteDerivedRanking(long id);
 @Select("SELECT id FROM iam_account WHERE id=#{id} FOR UPDATE") Long lockAccount(long id); @Select("SELECT role,student_id studentId FROM iam_account WHERE id=#{id}") StudentProfileRepository.AccountBinding findAccountBinding(long id);
 @Update("UPDATE iam_account SET student_id=NULL,auth_version=auth_version+1 WHERE id=#{accountId} AND student_id=#{studentId}") int clearAccountBinding(long accountId,long studentId); @Update("UPDATE iam_account SET student_id=#{studentId},auth_version=auth_version+1 WHERE id=#{accountId}") int bindAccount(long accountId,long studentId);
}
