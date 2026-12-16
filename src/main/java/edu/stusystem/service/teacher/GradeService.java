package edu.stusystem.service.teacher;

import edu.stusystem.service.common.grade.GradeGpaCalculator;
import edu.stusystem.aop.Audited;
import edu.stusystem.common.ApiException;
import edu.stusystem.entity.grade.GradeRecord;
import edu.stusystem.entity.grade.GradeRecordWrite;
import edu.stusystem.mapper.grade.GradeRecordRepository;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.common.event.ClassTerm;
import edu.stusystem.common.event.GradeChanged;
import edu.stusystem.common.event.StudentTerm;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Service
public class GradeService {
    private final ApplicationEventPublisher events;
    private final GradeGpaCalculator gpaCalculator;
    private final GradeRecordRepository gradeRecords;

    public GradeService(ApplicationEventPublisher events, GradeGpaCalculator gpaCalculator,
                        GradeRecordRepository gradeRecords) {
        this.events = events;
        this.gpaCalculator = gpaCalculator;
        this.gradeRecords = gradeRecords;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Audited(action = "GRADE_CREATE", targetType = "grade")
    public Map<String, Object> addGrade(CurrentUser actor, Map<String, Object> body) {
        lockTeacherGrantOwner(actor);
        ValidatedGrade grade = validateNewGrade(actor, body);
        if (!gradeRecords.insert(toWrite(grade), actor.id())) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_GRADE", "该学生此课程学期已有成绩");
        }
        events.publishEvent(new GradeChanged(List.of(new StudentTerm(grade.studentId(), grade.termId())),
                List.of(new ClassTerm(grade.classId(), grade.termId()))));
        return Map.of("created", true, "gradePoint", grade.gpa());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public GradeMutationPreview previewAddGrade(CurrentUser actor, Map<String, Object> body) {
        lockTeacherGrantOwner(actor);
        ValidatedGrade grade = validateNewGrade(actor, body);
        if (gradeRecords.existsByStudentCourseTerm(grade.studentId(), grade.courseId(), grade.termId())) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_GRADE", "该学生此课程学期已有成绩");
        }
        return new GradeMutationPreview("GRADE_CREATE", null, null, null, grade.classId(), null, grade.termId(),
                Map.of(), values(toWrite(grade), grade.classId()));
    }

    private ValidatedGrade validateNewGrade(CurrentUser actor, Map<String, Object> body) {
        long studentId = Long.parseLong(required(body, "studentId"));
        long courseId = Long.parseLong(required(body, "courseId"));
        long termId = Long.parseLong(required(body, "termId"));
        BigDecimal score = new BigDecimal(required(body, "score"));
        validateScore(score);
        gradeRecords.lockStudentProfiles(List.of(studentId));
        long classId = gradeRecords.classIdForStudent(studentId);
        gradeRecords.lockClasses(List.of(classId));
        gradeRecords.requireCourseExists(courseId);
        gradeRecords.requireTermExists(termId);
        requireGradeWriteAccess(actor, studentId, courseId);
        BigDecimal credits = body.containsKey("credits") ? new BigDecimal(required(body, "credits"))
                : gradeRecords.defaultCreditsForCourse(courseId);
        validateCredits(credits);
        String assessment = required(body, "assessmentType");
        if (!List.of("EXAM", "ASSESSMENT").contains(assessment)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ASSESSMENT", "考核性质无效");
        BigDecimal gpa = gpaCalculator.calculate(score).gradePoint();
        return new ValidatedGrade(studentId, courseId, termId, classId, credits, assessment, score, gpa);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Audited(action = "GRADE_BATCH_CREATE", targetType = "grade_batch")
    public Map<String, Object> addGradesBatch(CurrentUser actor, List<Map<String, Object>> items) {
        if (items == null || items.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_BATCH", "成绩批次不能为空");
        if (items.size() > 1000) throw new ApiException(HttpStatus.BAD_REQUEST, "BATCH_TOO_LARGE", "单批最多录入1000条成绩");
        lockTeacherGrantOwner(actor);
        var validated = new java.util.ArrayList<ValidatedGrade>(items.size());
        var studentIds = new java.util.ArrayList<Long>();
        var gradeKeys = new java.util.HashSet<String>();
        for (int i = 0; i < items.size(); i++) {
            try {
                Map<String, Object> body = items.get(i);
                long studentId = Long.parseLong(required(body, "studentId"));
                long courseId = Long.parseLong(required(body, "courseId"));
                long termId = Long.parseLong(required(body, "termId"));
                if (!gradeKeys.add(studentId + ":" + courseId + ":" + termId)) throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_GRADE", "批次内成绩记录重复");
                if (gradeRecords.existsByStudentCourseTerm(studentId, courseId, termId)) throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_GRADE", "该学生此课程学期已有成绩");
                BigDecimal score = new BigDecimal(required(body, "score"));
                validateScore(score);
                long classId = gradeRecords.classIdForStudent(studentId);
                requireGradeWriteAccess(actor, studentId, courseId);
                BigDecimal defaultCredits = gradeRecords.defaultCreditsForCourse(courseId);
                gradeRecords.requireTermExists(termId);
                BigDecimal credits = body.containsKey("credits") ? new BigDecimal(required(body, "credits")) : defaultCredits;
                validateCredits(credits);
                String assessment = required(body, "assessmentType");
                if (!List.of("EXAM", "ASSESSMENT").contains(assessment)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ASSESSMENT", "考核性质无效");
                validated.add(new ValidatedGrade(studentId, courseId, termId, classId, credits, assessment, score, gpaCalculator.calculate(score).gradePoint()));
                studentIds.add(studentId);
            } catch (RuntimeException e) {
                if (e instanceof ApiException api) throw new ApiException(api.status(), api.code(), "第" + (i + 1) + "条：" + api.getMessage());
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_GRADE_ROW", "第" + (i + 1) + "条成绩数据无效");
            }
        }
        gradeRecords.lockStudentProfiles(studentIds);
        var currentClasses = new java.util.HashMap<Long, Long>();
        for (long studentId : studentIds.stream().distinct().sorted().toList()) {
            currentClasses.put(studentId, gradeRecords.classIdForStudent(studentId));
        }
        var lockedGrades = new java.util.ArrayList<ValidatedGrade>(validated.size());
        var recheckedKeys = new java.util.HashSet<String>();
        for (int i = 0; i < validated.size(); i++) {
            ValidatedGrade grade = validated.get(i);
            long classId = currentClasses.get(grade.studentId());
            try { requireGradeWriteAccess(actor, grade.studentId(), grade.courseId()); }
            catch (ApiException e) { throw new ApiException(e.status(), e.code(), "第" + (i + 1) + "条：" + e.getMessage()); }
            String key = grade.studentId() + ":" + grade.courseId() + ":" + grade.termId();
            if (!recheckedKeys.add(key)) throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_GRADE", "第" + (i + 1) + "条：批次内成绩记录重复");
            if (gradeRecords.existsByStudentCourseTerm(grade.studentId(), grade.courseId(), grade.termId())) throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_GRADE", "第" + (i + 1) + "条：该学生此课程学期已有成绩");
            lockedGrades.add(new ValidatedGrade(grade.studentId(), grade.courseId(), grade.termId(), classId, grade.credits(), grade.assessment(), grade.score(), grade.gpa()));
        }
        validated = lockedGrades;
        gradeRecords.lockClasses(validated.stream().map(ValidatedGrade::classId).toList());
        var studentTerms = new java.util.LinkedHashSet<StudentTerm>();
        var classTerms = new java.util.LinkedHashSet<ClassTerm>();
        for (int i = 0; i < validated.size(); i++) {
            ValidatedGrade grade = validated.get(i);
            if (!gradeRecords.insert(new GradeRecordWrite(grade.studentId(), grade.courseId(), grade.termId(), grade.credits(), grade.assessment(), grade.score(), grade.gpa()), actor.id())) {
                throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_GRADE", "第" + (i + 1) + "条：该学生此课程学期已有成绩");
            }
            studentTerms.add(new StudentTerm(grade.studentId(), grade.termId()));
            classTerms.add(new ClassTerm(grade.classId(), grade.termId()));
        }
        events.publishEvent(new GradeChanged(List.copyOf(studentTerms), List.copyOf(classTerms)));
        return Map.of("created", validated.size());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Audited(action = "GRADE_UPDATE", targetType = "grade", targetIdArgument = 1)
    public Map<String, Object> updateGrade(CurrentUser actor, long gradeId, Map<String, Object> body) {
        lockTeacherGrantOwner(actor);
        ValidatedUpdate update = validateUpdate(actor, gradeId, body);
        if (!gradeRecords.updateIfVersionMatches(gradeId, update.version(), update.write())) {
            throw versionConflict();
        }
        var scopes = List.of(new StudentTerm(update.old().studentId(), update.old().termId()),
                new StudentTerm(update.write().studentId(), update.write().termId())).stream().distinct().toList();
        var classTerms = List.of(new ClassTerm(update.oldClass(), update.old().termId()),
                new ClassTerm(update.newClass(), update.write().termId())).stream().distinct().toList();
        events.publishEvent(new GradeChanged(scopes, classTerms));
        return Map.of("updated", true, "version", update.version() + 1);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public GradeMutationPreview previewUpdateGrade(CurrentUser actor, long gradeId, Map<String, Object> body) {
        lockTeacherGrantOwner(actor);
        ValidatedUpdate update = validateUpdate(actor, gradeId, body);
        return new GradeMutationPreview("GRADE_UPDATE", gradeId, update.version(), update.oldClass(), update.newClass(),
                update.old().termId(), update.write().termId(), values(update.old(), update.oldClass()),
                values(gradeId, update.version() + 1, update.write(), update.newClass()));
    }

    private ValidatedUpdate validateUpdate(CurrentUser actor, long gradeId, Map<String, Object> body) {
        GradeRecord old = gradeRecords.findByIdForUpdate(gradeId).orElseThrow(() -> new EmptyResultDataAccessException(1));
        long oldStudent = old.studentId(), oldCourse = old.courseId(), oldTerm = old.termId();
        long studentId = body.containsKey("studentId") ? Long.parseLong(required(body, "studentId")) : oldStudent;
        gradeRecords.lockStudentProfiles(List.of(oldStudent, studentId));
        long oldClass = gradeRecords.classIdForStudent(oldStudent);
        requireGradeWriteAccess(actor, oldStudent, oldCourse);
        long courseId = body.containsKey("courseId") ? Long.parseLong(required(body, "courseId")) : oldCourse;
        long termId = body.containsKey("termId") ? Long.parseLong(required(body, "termId")) : oldTerm;
        requireGradeWriteAccess(actor, studentId, courseId);
        long newClass = gradeRecords.classIdForStudent(studentId);
        gradeRecords.lockClasses(List.of(oldClass, newClass));
        gradeRecords.requireTermExists(termId);
        BigDecimal score = body.containsKey("score") ? new BigDecimal(required(body, "score")) : old.score();
        validateScore(score);
        BigDecimal credits = body.containsKey("credits") ? new BigDecimal(required(body, "credits"))
                : courseId != oldCourse ? gradeRecords.defaultCreditsForCourse(courseId)
                : old.creditsSnapshot();
        validateCredits(credits);
        String assessment = body.containsKey("assessmentType") ? required(body, "assessmentType") : old.assessmentType();
        if (!List.of("EXAM", "ASSESSMENT").contains(assessment)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ASSESSMENT", "考核性质无效");
        long version = Long.parseLong(required(body, "version"));
        if (version != old.version()) throw versionConflict();
        boolean destinationChanged = studentId != oldStudent || courseId != oldCourse || termId != oldTerm;
        if (destinationChanged && gradeRecords.existsByStudentCourseTerm(studentId, courseId, termId)) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_GRADE", "该学生此课程学期已有成绩");
        }
        GradeRecordWrite updated = new GradeRecordWrite(studentId, courseId, termId, credits, assessment, score,
                gpaCalculator.calculate(score).gradePoint());
        return new ValidatedUpdate(old, oldClass, newClass, version, updated);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Audited(action = "GRADE_DELETE", targetType = "grade", targetIdArgument = 1)
    public Map<String, Object> deleteGrade(CurrentUser actor, long gradeId, long version) {
        lockTeacherGrantOwner(actor);
        ValidatedDelete deletion = validateDelete(actor, gradeId, version);
        if (!gradeRecords.deleteIfVersionMatches(gradeId, version)) throw versionConflict();
        events.publishEvent(new GradeChanged(List.of(new StudentTerm(deletion.record().studentId(), deletion.record().termId())),
                List.of(new ClassTerm(deletion.classId(), deletion.record().termId()))));
        return Map.of("deleted", true);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public GradeMutationPreview previewDeleteGrade(CurrentUser actor, long gradeId, long version) {
        lockTeacherGrantOwner(actor);
        ValidatedDelete deletion = validateDelete(actor, gradeId, version);
        return new GradeMutationPreview("GRADE_DELETE", gradeId, version, deletion.classId(), null,
                deletion.record().termId(), null, values(deletion.record(), deletion.classId()), Map.of());
    }

    private ValidatedDelete validateDelete(CurrentUser actor, long gradeId, long version) {
        GradeRecord old = gradeRecords.findByIdForUpdate(gradeId).orElseThrow(() -> new EmptyResultDataAccessException(1));
        gradeRecords.lockStudentProfiles(List.of(old.studentId()));
        long classId = gradeRecords.classIdForStudent(old.studentId());
        gradeRecords.lockClasses(List.of(classId));
        requireGradeWriteAccess(actor, old.studentId(), old.courseId());
        if (version != old.version()) throw versionConflict();
        return new ValidatedDelete(old, classId);
    }

    private void requireGradeWriteAccess(CurrentUser actor, long studentId, long courseId) {
        if ("ADMIN".equals(actor.role())) return;
        if (!"TEACHER".equals(actor.role())) throw new ApiException(HttpStatus.FORBIDDEN, "SCOPE_DENIED", "无权维护成绩");
        if (!gradeRecords.hasTeacherGradeScope(actor.id(), studentId, courseId)) throw new ApiException(HttpStatus.FORBIDDEN, "SCOPE_DENIED", "不在授权教学范围内");
    }

    private void lockTeacherGrantOwner(CurrentUser actor) {
        if (actor != null && "TEACHER".equals(actor.role())
                && !gradeRecords.lockActiveTeacherAccount(actor.id())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "SCOPE_DENIED", "教师账户当前不可维护成绩");
        }
    }

    private static void validateScore(BigDecimal score) {
        if (score.compareTo(BigDecimal.ZERO) < 0 || score.compareTo(BigDecimal.valueOf(100)) > 0 || score.scale() > 2) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SCORE", "成绩必须在0到100之间且最多两位小数");
    }

    private static void validateCredits(BigDecimal credits) {
        if (credits.signum() < 0 || credits.scale() > 2 || credits.compareTo(new BigDecimal("999.99")) > 0) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CREDITS", "学分必须在0到999.99之间且最多两位小数");
    }

    private static String required(Map<String, Object> body, String key) {
        Object value = body.get(key);
        if (value == null || value.toString().isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "缺少必要字段: " + key);
        return value.toString().trim();
    }

    private static Map<String, Object> values(GradeRecord old, long classId) {
        return values(old.id(), old.version(), new GradeRecordWrite(old.studentId(), old.courseId(), old.termId(),
                old.creditsSnapshot(), old.assessmentType(), old.score(), old.gradePoint()), classId);
    }

    private static Map<String, Object> values(GradeRecordWrite grade, long classId) {
        var values = new java.util.LinkedHashMap<String, Object>();
        values.put("studentId", Long.toString(grade.studentId()));
        values.put("courseId", Long.toString(grade.courseId()));
        values.put("termId", Long.toString(grade.termId()));
        values.put("classId", Long.toString(classId));
        values.put("creditsSnapshot", grade.creditsSnapshot());
        values.put("assessmentType", grade.assessmentType());
        values.put("score", grade.score());
        values.put("gradePoint", grade.gradePoint());
        return Map.copyOf(values);
    }

    private static Map<String, Object> values(long id, long version, GradeRecordWrite grade, long classId) {
        var values = new java.util.LinkedHashMap<String, Object>(values(grade, classId));
        values.put("id", Long.toString(id));
        values.put("version", version);
        return Map.copyOf(values);
    }

    private static GradeRecordWrite toWrite(ValidatedGrade grade) {
        return new GradeRecordWrite(grade.studentId(), grade.courseId(), grade.termId(), grade.credits(),
                grade.assessment(), grade.score(), grade.gpa());
    }

    private static ApiException versionConflict() {
        return new ApiException(HttpStatus.CONFLICT, "VERSION_CONFLICT", "成绩已被其他操作修改");
    }

    private record ValidatedGrade(long studentId, long courseId, long termId, long classId,
                                  BigDecimal credits, String assessment, BigDecimal score, BigDecimal gpa) { }
    private record ValidatedUpdate(GradeRecord old, long oldClass, long newClass, long version,
                                   GradeRecordWrite write) { }
    private record ValidatedDelete(GradeRecord record, long classId) { }
}
