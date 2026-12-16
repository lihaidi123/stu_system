package edu.stusystem.service.common.grade;
import edu.stusystem.aop.Audited;
import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.common.event.ClassTerm;
import edu.stusystem.common.event.GradeChanged;
import edu.stusystem.common.event.StudentCensusChanged;
import edu.stusystem.common.event.StudentTerm;
import edu.stusystem.mapper.derived.DerivedDataMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

@Service
public class DerivedDataService {
    private final DerivedDataMapper mapper;
    private final ApplicationEventPublisher events;

    public DerivedDataService(DerivedDataMapper mapper, ApplicationEventPublisher events) {
        this.mapper = mapper;
        this.events = events;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Audited(action = "DERIVED_DATA_REBUILD", targetType = "system")
    public Map<String, Object> rebuildDerivedData(CurrentUser actor) {
        requireAdmin(actor);
        List<Long> students = mapper.findStudentIds();
        lockStudents(students);
        List<Long> classes = mapper.findClassIds();
        lockClasses(classes);
        mapper.deleteAllStudentTermSummaries();
        events.publishEvent(new StudentCensusChanged(classes));
        List<Long> terms = mapper.findTermIds();
        for (long student : students) {
            for (long term : terms) recalculate(student, term);
            recalculateAll(student);
        }
        mapper.deleteAllClassTermRankings();
        for (long classId : classes) for (long term : terms) recalculateRankings(classId, term);
        return Map.of("studentsRebuilt", students.size(), "classesRebuilt", classes.size(), "termsRebuilt", terms.size());
    }

    public void derive(GradeChanged event) {
        for (var scope : event.studentTerms()) recalculate(scope.studentId(), scope.termId());
        event.studentTerms().stream().map(StudentTerm::studentId).distinct().sorted().forEach(this::recalculateAll);
        for (var scope : event.classTerms()) recalculateRankings(scope.classId(), scope.termId());
    }

    public void synchronizeCensus(StudentCensusChanged event) {
        for (long classId : event.classIds().stream().distinct().sorted().toList()) {
            mapper.synchronizeClassCensus(classId);
        }
    }

    private void recalculate(long studentId, long termId) {
        var rows = mapper.findGradeFacts(studentId, termId);
        if (rows.isEmpty()) {
            mapper.deleteStudentTermSummary(studentId, termId);
            return;
        }
        mapper.saveStudentTermSummary(aggregate(studentId, mapper.findTermCode(termId), termId, rows));
    }

    private void recalculateAll(long studentId) {
        var rows = mapper.findAllGradeFacts(studentId);
        if (rows.isEmpty()) {
            mapper.deleteAllScopeStudentTermSummary(studentId);
            return;
        }
        mapper.saveStudentTermSummary(aggregate(studentId, "ALL", null, rows));
    }

    private DerivedDataMapper.StudentTermSummary aggregate(long studentId, String scopeKey, Long termId,
                                                           List<DerivedDataMapper.GradeFact> rows) {
        BigDecimal total = BigDecimal.ZERO, weights = BigDecimal.ZERO, weighted = BigDecimal.ZERO;
        BigDecimal gp = BigDecimal.ZERO, credits = BigDecimal.ZERO, passed = BigDecimal.ZERO;
        for (var row : rows) {
            BigDecimal score = row.score();
            BigDecimal courseCredits = row.creditsSnapshot();
            BigDecimal weight = "EXAM".equals(row.assessmentType()) ? courseCredits : courseCredits.divide(BigDecimal.valueOf(2));
            BigDecimal point = row.gradePoint();
            total = total.add(score); weights = weights.add(weight); weighted = weighted.add(score.multiply(weight));
            gp = gp.add(point.multiply(weight)); credits = credits.add(courseCredits);
            if (score.compareTo(BigDecimal.valueOf(60)) >= 0) passed = passed.add(courseCredits);
        }
        BigDecimal average = weights.signum() == 0 ? null : weighted.divide(weights, 2, RoundingMode.HALF_UP);
        BigDecimal gpa = weights.signum() == 0 ? null : gp.divide(weights, 2, RoundingMode.HALF_UP);
        return new DerivedDataMapper.StudentTermSummary(studentId, scopeKey, termId, rows.size(), total,
                weights, average, gpa, credits, passed);
    }

    private void recalculateRankings(long classId, long termId) {
        mapper.lockClass(classId);
        var rows = mapper.findRankingCandidates(classId, termId);
        var eligible = rows.stream().filter(row -> row.weightSum().signum() > 0)
                .map(row -> new GradeRanking.Candidate(row.studentId(), row.weightedTotal(), row.weightSum())).toList();
        mapper.deleteClassTermRankings(classId, termId);
        for (var ranked : GradeRanking.rank(eligible)) {
            mapper.insertClassTermRanking(ranked.studentId(), classId, termId, ranked.weightedTotal(), ranked.weightSum(), ranked.rank());
        }
    }

    private void lockClasses(List<Long> classIds) {
        for (long classId : classIds.stream().distinct().sorted().toList()) mapper.lockClass(classId);
    }

    private void lockStudents(List<Long> studentIds) {
        for (long studentId : studentIds.stream().distinct().sorted().toList()) mapper.lockStudent(studentId);
    }

    private static void requireAdmin(CurrentUser actor) {
        if (actor == null || !"ADMIN".equals(actor.role())) throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_REQUIRED", "仅管理员可执行该操作");
    }
}
