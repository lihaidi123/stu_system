package edu.stusystem.mapper.grade;
import org.apache.ibatis.annotations.*; import java.util.*;
@Mapper public interface GradeReadPlusMapper {
 Long countGrades(@Param("f") GradeReadMapper.GradeFilter f); List<Map<String,Object>> findGrades(@Param("f") GradeReadMapper.GradeFilter f,@Param("limit") Integer limit,@Param("offset") Long offset);
 Long lockStudentClass(long studentId); Long lockClass(long classId); boolean hasStaffClassGrant(long accountId,long classId); boolean isStudentInClass(long studentId,long classId); Integer classRank(long studentId,long classId,long termId); List<Map<String,Object>> termOrder(); List<Long> adminClassIds(Long requestedClassId); List<Long> staffClassIds(long accountId,Long requestedClassId); List<Map<String,Object>> scopedRankings(@Param("f") GradeReadMapper.RankingFilter f,Integer limit); List<Map<String,Object>> scopedClassAnalytics(@Param("f") GradeReadMapper.GradeFilter f,Integer limit);
}
