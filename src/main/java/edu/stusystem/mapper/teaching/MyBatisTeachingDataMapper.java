package edu.stusystem.mapper.teaching;
import org.springframework.stereotype.Repository;
@Repository public class MyBatisTeachingDataMapper implements TeachingDataMapper {
 private final TeachingDataPlusMapper m; public MyBatisTeachingDataMapper(TeachingDataPlusMapper m){this.m=m;}
 public boolean departmentNameExists(String x){return m.departmentNameExists(x);} public void insertDepartment(String x){m.insertDepartment(x);} public boolean departmentExists(long x){return m.departmentExists(x);} public boolean classNameExists(String x){return m.classNameExists(x);} public boolean courseNameExists(String x){return m.courseNameExists(x);} public void insertClass(String a,Object b,Object c){m.insertClass(a,b,c);} public boolean termCodeExists(String x){return m.termCodeExists(x);} public boolean termOrderExists(String a,int b){return m.termOrderExists(a,b);} public void insertTerm(String a,String b,String c,Object d){m.insertTerm(a,b,c,d);} public void insertCourse(String a,Object b,Object c){m.insertCourse(a,b,c);} public void insertTeacherCourseScope(long a,Object b){m.insertTeacherCourseScope(a,b);} public void insertStaffClassScope(long a,Object b){m.insertStaffClassScope(a,b);}
}
