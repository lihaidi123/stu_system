package edu.stusystem.service;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.common.event.GradeChanged;
import edu.stusystem.common.event.StudentCensusChanged;
import edu.stusystem.service.common.grade.DerivedDataService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Compatibility facade. Business rules and persistence are owned by focused services and mappers. */
@Service
public class DomainService {
    private final edu.stusystem.service.common.DomainService delegate;
    private final DerivedDataService derived;
    private final edu.stusystem.service.admin.TeachingAdminService teaching;
    public DomainService(edu.stusystem.service.common.DomainService delegate, DerivedDataService derived,
                         edu.stusystem.service.admin.TeachingAdminService teaching) {
        this.delegate=delegate; this.derived=derived; this.teaching=teaching;
    }
    private static CurrentUser user(edu.stusystem.security.CurrentUser u) { return u==null?null:new CurrentUser(u.id(),u.username(),u.realName(),u.role(),u.authVersion(),u.studentId()); }
    public List<Map<String,Object>> list(String kind){return delegate.list(kind);}
    public Map<String,Object> create(edu.stusystem.security.CurrentUser a,String k,Map<String,Object>b){return delegate.create(user(a),k,b);}
    public Map<String,Object> addStudentsBatch(edu.stusystem.security.CurrentUser a,List<Map<String,Object>>x){return delegate.addStudentsBatch(user(a),x);}
    public Map<String,Object> updateStudent(edu.stusystem.security.CurrentUser a,long i,Map<String,Object>b){return delegate.updateStudent(user(a),i,b);}
    public Map<String,Object> deleteStudent(edu.stusystem.security.CurrentUser a,long i){return delegate.deleteStudent(user(a),i);}
    public Map<String,Object> bindStudentAccount(edu.stusystem.security.CurrentUser a,long i,Map<String,Object>b){return delegate.bindStudentAccount(user(a),i,b);}
    public Map<String,Object> rebuildDerivedData(edu.stusystem.security.CurrentUser a){return delegate.rebuildDerivedData(user(a));}
    public Map<String,Object> students(edu.stusystem.security.CurrentUser u,int p,int s,String k,Long c){return delegate.students(user(u),p,s,k,c);}
    public Map<String,Object> studentAdminList(int p,int s,String k,Long c){return delegate.studentAdminList(p,s,k,c);}
    public List<Map<String,Object>> grades(edu.stusystem.security.CurrentUser u,Long st,Long t){return delegate.grades(user(u),st,t);}
    public List<Map<String,Object>> grades(edu.stusystem.security.CurrentUser u,Long st,Long t,Long c,Long co,BigDecimal min,BigDecimal max,String k){return delegate.grades(user(u),st,t,c,co,min,max,k);}
    public Map<String,Object> gradePageForStudent(edu.stusystem.security.CurrentUser u,Long t,int p,int s){return delegate.gradePageForStudent(user(u),t,p,s);}
    public Map<String,Object> gradePage(edu.stusystem.security.CurrentUser u,Long st,Long t,Long c,Long co,BigDecimal min,BigDecimal max,String k,int p,int s){return delegate.gradePage(user(u),st,t,c,co,min,max,k,p,s);}
    public List<Map<String,Object>> gradeExportRows(edu.stusystem.security.CurrentUser u,Long st,Long t,Long c,Long co,BigDecimal min,BigDecimal max,String k){return delegate.gradeExportRows(user(u),st,t,c,co,min,max,k);}
    public List<Map<String,Object>> summary(edu.stusystem.security.CurrentUser u,Long st,Long t){return delegate.summary(user(u),st,t);}
    public List<Map<String,Object>> summary(edu.stusystem.security.CurrentUser u,Long st,Long t,Long c){return delegate.summary(user(u),st,t,c);}
    public Map<String,Object> studentGradeDetail(edu.stusystem.security.CurrentUser u,Long st,Long t,Long c){return delegate.studentGradeDetail(user(u),st,t,c);}
    public Map<String,Object> analyticsOverview(edu.stusystem.security.CurrentUser u,Long t,Long c,Long co){return delegate.analyticsOverview(user(u),t,c,co);}
    public Map<String,Object> addGrade(edu.stusystem.security.CurrentUser a,Map<String,Object>b){return delegate.addGrade(user(a),b);}
    public Map<String,Object> addGradesBatch(edu.stusystem.security.CurrentUser a,List<Map<String,Object>>b){return delegate.addGradesBatch(user(a),b);}
    public Map<String,Object> updateGrade(edu.stusystem.security.CurrentUser a,long i,Map<String,Object>b){return delegate.updateGrade(user(a),i,b);}
    public Map<String,Object> deleteGrade(edu.stusystem.security.CurrentUser a,long i,long v){return delegate.deleteGrade(user(a),i,v);}
    public List<Map<String,Object>> rankings(edu.stusystem.security.CurrentUser u,long c,long t){return delegate.rankings(user(u),c,t);}
    public List<Map<String,Object>> allTermRankings(edu.stusystem.security.CurrentUser u,long c){return delegate.allTermRankings(user(u),c);}
    public void assign(edu.stusystem.security.CurrentUser a,long id,String scope,long target){delegate.assign(user(a),id,scope,target);}
    public List<Map<String,Object>> accounts(){return teaching.accounts();}
    public List<Map<String,Object>> accountExportRows(edu.stusystem.security.CurrentUser a,String k,String r,String s){return teaching.accountExportRows(user(a),k,r,s);}
    public List<Map<String,Object>> auditEvents(int n){return delegate.auditEvents(n);}
    public List<Map<String,Object>> classStatistics(Long d,Integer y){return delegate.classStatistics(d,y);}
    public Map<String,Object> options(edu.stusystem.security.CurrentUser u){return delegate.options(user(u));}
    public void derive(GradeChanged event){derived.derive(event);}
    public void synchronizeCensus(StudentCensusChanged event){derived.synchronizeCensus(event);}
}
