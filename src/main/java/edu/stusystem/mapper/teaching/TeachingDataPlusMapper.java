package edu.stusystem.mapper.teaching;
import org.apache.ibatis.annotations.*;
@Mapper public interface TeachingDataPlusMapper {
 @Select("SELECT EXISTS(SELECT 1 FROM academic_department WHERE name=#{name})") boolean departmentNameExists(String name);
 @Insert("INSERT INTO academic_department(name) VALUES(#{name})") void insertDepartment(String name);
 @Select("SELECT EXISTS(SELECT 1 FROM academic_department WHERE id=#{id})") boolean departmentExists(long id);
 @Select("SELECT EXISTS(SELECT 1 FROM academic_class WHERE name=#{name})") boolean classNameExists(String name);
 @Select("SELECT EXISTS(SELECT 1 FROM course_catalog WHERE name=#{name})") boolean courseNameExists(String name);
 @Insert("INSERT INTO academic_class(name,entry_year,department_id) VALUES(#{name},#{entryYear},#{departmentId})") void insertClass(String name,Object entryYear,Object departmentId);
 @Select("SELECT EXISTS(SELECT 1 FROM academic_term WHERE code=#{code})") boolean termCodeExists(String code);
 @Select("SELECT EXISTS(SELECT 1 FROM academic_term WHERE academic_year=#{academicYear} AND term_order=#{termOrder})") boolean termOrderExists(String academicYear,int termOrder);
 @Insert("INSERT INTO academic_term(code,name,academic_year,term_order) VALUES(#{code},#{name},#{academicYear},#{termOrder})") void insertTerm(String code,String name,String academicYear,Object termOrder);
 @Insert("INSERT INTO course_catalog(name,default_credits,department_id) VALUES(#{name},#{defaultCredits},#{departmentId})") void insertCourse(String name,Object defaultCredits,Object departmentId);
 @Insert("INSERT IGNORE INTO teacher_course_scope(teacher_account_id,course_id) VALUES(#{accountId},#{courseId})") void insertTeacherCourseScope(long accountId,Object courseId);
 @Insert("INSERT IGNORE INTO staff_class_scope(staff_account_id,class_id) VALUES(#{accountId},#{classId})") void insertStaffClassScope(long accountId,Object classId);
}
