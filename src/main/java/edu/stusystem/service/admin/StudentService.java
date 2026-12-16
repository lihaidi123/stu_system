package edu.stusystem.service.admin;
import edu.stusystem.aop.Audited;
import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.student.StudentProfile;
import edu.stusystem.mapper.student.StudentProfileRepository;
import edu.stusystem.common.event.ClassTerm;
import edu.stusystem.common.event.GradeChanged;
import edu.stusystem.common.event.StudentCensusChanged;
import org.springframework.http.HttpStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class StudentService {
    private final StudentProfileRepository students;
    private final ApplicationEventPublisher events;

    public StudentService(StudentProfileRepository students, ApplicationEventPublisher events) {
        this.students = students;
        this.events = events;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void createStudent(Map<String, Object> body) {
        StudentInput student = validateStudent(body);
        if (studentNumberExists(student.studentNo(), null)) {
            throw new ApiException(HttpStatus.CONFLICT, "STUDENT_NUMBER_EXISTS", "学号已存在");
        }
        lockClasses(List.of(student.classId()));
        requireClassDepartment(student.classId(), student.departmentId());
        try {
            students.insert(toProfile(0, student, null));
        } catch (org.springframework.dao.DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "STUDENT_NUMBER_EXISTS", "学号已存在");
        }
        events.publishEvent(new StudentCensusChanged(List.of(student.classId())));
    }

    public Map<String, Object> aiPreviewCreate(CurrentUser actor, Map<String, Object> body) {
        requireAdmin(actor);
        StudentInput student = validateStudent(body);
        if (studentNumberExists(student.studentNo(), null)) {
            throw new ApiException(HttpStatus.CONFLICT, "STUDENT_NUMBER_EXISTS", "学号已存在");
        }
        requireClassDepartment(student.classId(), student.departmentId());
        return profileView(0, student.studentNo(), student.fullName(), student.gender(),
                student.departmentId(), student.classId(), student.major(), null);
    }

    public Map<String, Object> aiSnapshot(CurrentUser actor, long studentId) {
        requireAdmin(actor);
        StudentProfile profile = requireProfile(studentId);
        return profileView(profile.id(), profile.studentNo(), profile.fullName(), profile.gender(),
                profile.departmentId(), profile.classId(), profile.major(), profile.accountId());
    }

    /** Lock an AI administrative draft's student target before its final revalidation. */
    public void lockAiDraftTarget(CurrentUser actor, long studentId) {
        requireAdmin(actor);
        lockStudentProfiles(List.of(studentId));
    }

    public Map<String, Object> aiPreviewUpdate(CurrentUser actor, long studentId, Map<String, Object> changes) {
        requireAdmin(actor);
        StudentProfile old = requireProfile(studentId);
        var merged = new java.util.LinkedHashMap<String, Object>();
        merged.put("studentNo", old.studentNo());
        merged.put("fullName", old.fullName());
        merged.put("gender", old.gender());
        merged.put("departmentId", Long.toString(old.departmentId()));
        merged.put("classId", Long.toString(old.classId()));
        merged.put("major", old.major());
        merged.putAll(changes);
        StudentInput student = validateStudent(merged);
        if (studentNumberExists(student.studentNo(), studentId)) {
            throw new ApiException(HttpStatus.CONFLICT, "STUDENT_NUMBER_EXISTS", "学号已存在");
        }
        requireClassDepartment(student.classId(), student.departmentId());
        return profileView(studentId, student.studentNo(), student.fullName(), student.gender(),
                student.departmentId(), student.classId(), student.major(), old.accountId());
    }

    public Map<String, Object> aiPreviewDelete(CurrentUser actor, long studentId) {
        return aiPreviewDelete(actor, studentId, false);
    }

    public Map<String, Object> aiPreviewDelete(CurrentUser actor, long studentId, boolean unbindAccount) {
        requireAdmin(actor);
        StudentProfile profile = requireProfile(studentId);
        if (students.countGrades(studentId) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "STUDENT_HAS_GRADES", "已有成绩的学生档案不能删除");
        }
        if (profile.accountId() != null && !unbindAccount) {
            throw new ApiException(HttpStatus.CONFLICT, "STUDENT_ACCOUNT_BOUND", "请先显式解除学生账户绑定");
        }
        return aiSnapshot(actor, studentId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Audited(action = "STUDENT_BATCH_CREATE", targetType = "student_batch")
    public Map<String, Object> addStudentsBatch(CurrentUser actor, List<Map<String, Object>> items) {
        requireAdmin(actor);
        if (items == null || items.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_BATCH", "学生批次不能为空");
        if (items.size() > 1000) throw new ApiException(HttpStatus.BAD_REQUEST, "BATCH_TOO_LARGE", "单批最多新增1000名学生");
        var validated = new java.util.ArrayList<StudentInput>(items.size());
        var numbers = new java.util.HashSet<String>();
        for (int i = 0; i < items.size(); i++) {
            try {
                StudentInput student = validateStudent(items.get(i));
                if (!numbers.add(student.studentNo()) || studentNumberExists(student.studentNo(), null)) {
                    throw new ApiException(HttpStatus.CONFLICT, "STUDENT_NUMBER_EXISTS", "学号重复");
                }
                requireClassDepartment(student.classId(), student.departmentId());
                validated.add(student);
            } catch (RuntimeException e) {
                if (e instanceof ApiException api) throw new ApiException(api.status(), api.code(), "第" + (i + 1) + "条：" + api.getMessage());
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STUDENT_ROW", "第" + (i + 1) + "条学生档案无效");
            }
        }
        lockClasses(validated.stream().map(StudentInput::classId).toList());
        var affectedClasses = new java.util.LinkedHashSet<Long>();
        for (int i = 0; i < validated.size(); i++) {
            StudentInput student = validated.get(i);
            try {
                students.insert(toProfile(0, student, null));
            } catch (org.springframework.dao.DuplicateKeyException e) {
                throw new ApiException(HttpStatus.CONFLICT, "STUDENT_NUMBER_EXISTS", "第" + (i + 1) + "条：学号已存在");
            }
            affectedClasses.add(student.classId());
        }
        events.publishEvent(new StudentCensusChanged(List.copyOf(affectedClasses)));
        return Map.of("created", validated.size());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Audited(action = "STUDENT_UPDATE", targetType = "student", targetIdArgument = 1)
    public Map<String, Object> updateStudent(CurrentUser actor, long studentId, Map<String, Object> body) {
        requireAdmin(actor);
        lockStudentProfiles(List.of(studentId));
        StudentProfile old = requireProfile(studentId);
        long oldClass = old.classId();
        String studentNo = body.containsKey("studentNo") ? required(body, "studentNo") : old.studentNo();
        String fullName = body.containsKey("fullName") ? required(body, "fullName") : old.fullName();
        String gender = body.containsKey("gender") ? (String) body.get("gender") : old.gender();
        long departmentId = body.containsKey("departmentId") ? parseId(body, "departmentId") : old.departmentId();
        long classId = body.containsKey("classId") ? parseId(body, "classId") : oldClass;
        String major = body.containsKey("major") ? required(body, "major") : old.major();
        if (studentNumberExists(studentNo, studentId)) throw new ApiException(HttpStatus.CONFLICT, "STUDENT_NUMBER_EXISTS", "学号已存在");
        requireClassDepartment(classId, departmentId);
        lockClasses(List.of(oldClass, classId));
        try {
            students.update(new StudentProfile(studentId, studentNo, fullName, gender, departmentId, classId, major, old.accountId()));
        } catch (org.springframework.dao.DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "STUDENT_NUMBER_EXISTS", "学号已存在");
        }
        Long accountId = old.accountId();
        if (accountId != null && (!fullName.equals(old.fullName()) || !studentNo.equals(old.studentNo()))) {
            try {
                students.updateAccountIdentity(accountId, studentNo, fullName);
            } catch (org.springframework.dao.DuplicateKeyException e) {
                throw new ApiException(HttpStatus.CONFLICT, "STUDENT_NUMBER_EXISTS", "学号已被其他账户使用");
            }
        }
        var affectedClasses = List.of(oldClass, classId).stream().distinct().toList();
        if (oldClass != classId) {
            events.publishEvent(new StudentCensusChanged(affectedClasses));
            var terms = students.findGradeTermIds(studentId);
            var classTerms = new java.util.ArrayList<ClassTerm>();
            for (long termId : terms) {
                classTerms.add(new ClassTerm(oldClass, termId));
                classTerms.add(new ClassTerm(classId, termId));
            }
            if (!classTerms.isEmpty()) events.publishEvent(new GradeChanged(List.of(), classTerms.stream().distinct().toList()));
        }
        return Map.of("updated", true, "classChanged", oldClass != classId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Audited(action = "STUDENT_DELETE", targetType = "student", targetIdArgument = 1)
    public Map<String, Object> deleteStudent(CurrentUser actor, long studentId) {
        requireAdmin(actor);
        lockStudentProfiles(List.of(studentId));
        StudentProfile student = requireProfile(studentId);
        int gradeCount = students.countGrades(studentId);
        if (gradeCount > 0) throw new ApiException(HttpStatus.CONFLICT, "STUDENT_HAS_GRADES", "已有成绩的学生档案不能删除");
        if (student.accountId() != null) throw new ApiException(HttpStatus.CONFLICT, "STUDENT_ACCOUNT_BOUND", "请先显式解除学生账户绑定");
        long classId = student.classId();
        lockClasses(List.of(classId));
        students.deleteDerivedRows(studentId);
        if (students.delete(studentId) != 1) throw new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "学生档案不存在");
        events.publishEvent(new StudentCensusChanged(List.of(classId)));
        return Map.of("deleted", true);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Audited(action = "STUDENT_ACCOUNT_BINDING", targetType = "student", targetIdArgument = 1)
    public Map<String, Object> bindStudentAccount(CurrentUser actor, long studentId, Map<String, Object> body) {
        requireAdmin(actor);
        if (!body.containsKey("accountId")) throw new ApiException(HttpStatus.BAD_REQUEST, "ACCOUNT_ID_REQUIRED", "必须明确提交 accountId；使用 null 解除绑定");
        lockStudentProfiles(List.of(studentId));
        StudentProfile profile = requireProfile(studentId);
        Long oldAccount = profile.accountId();
        Object requested = body.get("accountId");
        Long newAccount = requested == null ? null : parseId(Map.of("accountId", requested), "accountId");
        if (java.util.Objects.equals(oldAccount, newAccount)) return Map.of("updated", true, "changed", false);
        var accountIds = java.util.stream.Stream.of(oldAccount, newAccount).filter(java.util.Objects::nonNull).toList();
        for (long accountId : accountIds.stream().distinct().sorted().toList()) {
            try {
                students.lockAccount(accountId);
            } catch (org.springframework.dao.EmptyResultDataAccessException missing) {
                throw new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "账户不存在");
            }
        }
        if (newAccount != null) {
            var account = students.findAccountBinding(newAccount).orElseThrow(() ->
                    new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "账户不存在"));
            if (!"STUDENT".equals(account.role())) throw new ApiException(HttpStatus.CONFLICT, "ACCOUNT_ROLE_MISMATCH", "学生档案只能绑定 STUDENT 账户");
            Long linkedStudent = account.studentId();
            if (linkedStudent != null && linkedStudent != studentId) throw new ApiException(HttpStatus.CONFLICT, "ACCOUNT_ALREADY_BOUND", "账户已绑定其他学生档案");
        }
        if (oldAccount != null) students.clearAccountBinding(oldAccount, studentId);
        students.updateProfileAccount(studentId, newAccount);
        if (newAccount != null) students.bindAccount(newAccount, studentId);
        return Map.of("updated", true, "changed", true);
    }

    private StudentInput validateStudent(Map<String, Object> body) {
        String gender = body.get("gender") == null ? null : body.get("gender").toString();
        if (gender != null && !List.of("MALE", "FEMALE", "OTHER").contains(gender)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_GENDER", "性别值无效");
        return new StudentInput(required(body, "studentNo"), required(body, "fullName"), gender,
                parseId(body, "departmentId"), parseId(body, "classId"), required(body, "major"));
    }

    private boolean studentNumberExists(String studentNo, Long exceptId) {
        return students.existsByStudentNo(studentNo, exceptId);
    }

    private void requireClassDepartment(long classId, long departmentId) {
        Long classDepartment = students.findClassDepartmentId(classId);
        if (classDepartment == null || classDepartment != departmentId) throw new ApiException(HttpStatus.BAD_REQUEST, "CLASS_DEPARTMENT_MISMATCH", "学生学院必须与班级所属学院一致");
    }

    private void lockClasses(List<Long> classIds) {
        for (long classId : classIds.stream().distinct().sorted().toList()) students.lockClass(classId);
    }

    private void lockStudentProfiles(List<Long> studentIds) {
        for (long studentId : studentIds.stream().distinct().sorted().toList()) requireProfileForUpdate(studentId);
    }

    private StudentProfile requireProfile(long studentId) {
        return students.findById(studentId).orElseThrow(() -> new org.springframework.dao.EmptyResultDataAccessException(1));
    }

    private StudentProfile requireProfileForUpdate(long studentId) {
        return students.findByIdForUpdate(studentId).orElseThrow(() -> new org.springframework.dao.EmptyResultDataAccessException(1));
    }

    private static StudentProfile toProfile(long id, StudentInput input, Long accountId) {
        return new StudentProfile(id, input.studentNo(), input.fullName(), input.gender(), input.departmentId(), input.classId(), input.major(), accountId);
    }

    private static Map<String, Object> profileView(long id, String studentNo, String fullName, String gender,
            long departmentId, long classId, String major, Long accountId) {
        var result = new java.util.LinkedHashMap<String, Object>();
        result.put("id", Long.toString(id));
        result.put("studentNo", studentNo);
        result.put("fullName", fullName);
        result.put("gender", gender);
        result.put("departmentId", Long.toString(departmentId));
        result.put("classId", Long.toString(classId));
        result.put("major", major);
        result.put("accountBound", accountId != null);
        return result;
    }

    private static long parseId(Map<String, Object> body, String key) {
        try { return Long.parseLong(required(body, key)); }
        catch (NumberFormatException e) { throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ID", "字段 " + key + " 必须是有效ID"); }
    }

    private static String required(Map<String, Object> body, String key) {
        Object value = body.get(key);
        if (value == null || value.toString().isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "缺少必要字段: " + key);
        return value.toString().trim();
    }

    private static void requireAdmin(CurrentUser actor) {
        if (actor == null || !"ADMIN".equals(actor.role())) throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_REQUIRED", "仅管理员可执行该操作");
    }

    private record StudentInput(String studentNo, String fullName, String gender, long departmentId, long classId, String major) { }
}
