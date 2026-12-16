package edu.stusystem.service.common;

import edu.stusystem.service.admin.DomainCreateService;
import edu.stusystem.service.admin.StudentService;
import edu.stusystem.service.admin.TeachingAdminService;
import edu.stusystem.service.common.grade.DerivedDataService;
import edu.stusystem.service.common.grade.GradeQueryService;
import edu.stusystem.service.student.StudentQueryService;
import edu.stusystem.service.teacher.GradeService;
import edu.stusystem.common.CurrentUser;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Service
public class DomainService {
    private final StudentService studentService;
    private final GradeService gradeService;
    private final GradeQueryService gradeQueries;
    private final StudentQueryService studentQueries;
    private final TeachingAdminService teachingAdmin;
    private final DomainCreateService domainCreate;
    private final DerivedDataService derivedData;
    public DomainService(StudentService studentService, GradeService gradeService, GradeQueryService gradeQueries, StudentQueryService studentQueries, TeachingAdminService teachingAdmin, DomainCreateService domainCreate, DerivedDataService derivedData) { this.studentService = studentService; this.gradeService = gradeService; this.gradeQueries = gradeQueries; this.studentQueries = studentQueries; this.teachingAdmin = teachingAdmin; this.domainCreate = domainCreate; this.derivedData = derivedData; }
    public List<Map<String,Object>> list(String kind) {
        return teachingAdmin.list(kind);
    }
    public Map<String,Object> create(CurrentUser actor,String kind, Map<String,Object> body) {
        return domainCreate.create(actor,kind,body);
    }
    public Map<String,Object> addStudentsBatch(CurrentUser actor,List<Map<String,Object>> items) {
        return studentService.addStudentsBatch(actor,items);
    }
    public Map<String,Object> updateStudent(CurrentUser actor,long studentId,Map<String,Object> body) {
        return studentService.updateStudent(actor,studentId,body);
    }
    public Map<String,Object> deleteStudent(CurrentUser actor,long studentId) {
        return studentService.deleteStudent(actor,studentId);
    }
    public Map<String,Object> bindStudentAccount(CurrentUser actor,long studentId,Map<String,Object> body) {
        return studentService.bindStudentAccount(actor,studentId,body);
    }
    public Map<String,Object> addGrade(CurrentUser actor,Map<String,Object> body) { return gradeService.addGrade(actor,body); }
    public Map<String,Object> addGradesBatch(CurrentUser actor,List<Map<String,Object>> items) { return gradeService.addGradesBatch(actor,items); }
    public Map<String,Object> updateGrade(CurrentUser actor,long gradeId,Map<String,Object> body) { return gradeService.updateGrade(actor,gradeId,body); }
    public Map<String,Object> deleteGrade(CurrentUser actor,long gradeId,long version) { return gradeService.deleteGrade(actor,gradeId,version); }
    public Map<String,Object> rebuildDerivedData(CurrentUser actor){
        return derivedData.rebuildDerivedData(actor);
    }
    public Map<String,Object> students(CurrentUser user,int page,int pageSize,String keyword,Long classId) {
        return studentQueries.students(user,page,pageSize,keyword,classId);
    }
    public Map<String,Object> studentAdminList(int page,int pageSize,String keyword,Long classId){
        return studentQueries.studentAdminList(page,pageSize,keyword,classId);
    }
    public List<Map<String,Object>> grades(CurrentUser user, Long requestedStudent, Long termId) {
        return gradeQueries.grades(user,requestedStudent,termId);
    }
    public List<Map<String,Object>> grades(CurrentUser user,Long requestedStudent,Long termId,Long classId,Long courseId,BigDecimal scoreMin,BigDecimal scoreMax,String keyword) {
        return gradeQueries.grades(user,requestedStudent,termId,classId,courseId,scoreMin,scoreMax,keyword);
    }
    public Map<String,Object> gradePageForStudent(CurrentUser user,Long termId,int page,int pageSize) {
        return gradeQueries.gradePageForStudent(user,termId,page,pageSize);
    }
    public Map<String,Object> gradePage(CurrentUser user,Long studentId,Long termId,Long classId,Long courseId,BigDecimal scoreMin,BigDecimal scoreMax,String keyword,int page,int pageSize){
        return gradeQueries.gradePage(user,studentId,termId,classId,courseId,scoreMin,scoreMax,keyword,page,pageSize);
    }
    public List<Map<String,Object>> gradeExportRows(CurrentUser user,Long studentId,Long termId,Long classId,Long courseId,BigDecimal scoreMin,BigDecimal scoreMax,String keyword){
        return gradeQueries.gradeExportRows(user,studentId,termId,classId,courseId,scoreMin,scoreMax,keyword);
    }
    public List<Map<String,Object>> summary(CurrentUser user,Long studentId,Long termId){return gradeQueries.summary(user,studentId,termId,null);}
    public List<Map<String,Object>> summary(CurrentUser user,Long studentId,Long termId,Long courseId){
        return gradeQueries.summary(user,studentId,termId,courseId);
    }
    public Map<String,Object> studentGradeDetail(CurrentUser user,Long studentId,Long termId,Long courseId){
        return gradeQueries.studentGradeDetail(user,studentId,termId,courseId);
    }
    public Map<String,Object> analyticsOverview(CurrentUser user,Long termId,Long classId,Long courseId){
        return gradeQueries.analyticsOverview(user,termId,classId,courseId);
    }
    public List<Map<String,Object>> rankings(CurrentUser user,long classId,long termId) {
        return gradeQueries.rankings(user,classId,termId);
    }
    public List<Map<String,Object>> allTermRankings(CurrentUser user,long classId) {
        return gradeQueries.allTermRankings(user,classId);
    }
    public void assign(CurrentUser actor,long accountId,String scopeType,long targetId){
        teachingAdmin.assign(actor,accountId,scopeType,targetId);
    }
    public List<Map<String,Object>> accounts(){return teachingAdmin.accounts();}
    public List<Map<String,Object>> accountExportRows(CurrentUser actor,String keyword,String role,String status){
        return teachingAdmin.accountExportRows(actor,keyword,role,status);
    }
    public List<Map<String,Object>> auditEvents(int limit){return teachingAdmin.auditEvents(limit);}
    public List<Map<String,Object>> classStatistics(Long departmentId,Integer entryYear){
        return teachingAdmin.classStatistics(departmentId,entryYear);
    }
    public Map<String,Object> options(CurrentUser user){
        return teachingAdmin.options(user);
    }
}
