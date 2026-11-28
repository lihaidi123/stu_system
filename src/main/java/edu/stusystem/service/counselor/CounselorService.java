package edu.stusystem.service.counselor;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.admin.TeachingAdminService;
import edu.stusystem.service.common.grade.GradeQueryService;
import edu.stusystem.service.student.StudentQueryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Service
public class CounselorService {
    private final StudentQueryService students;
    private final GradeQueryService grades;
    private final TeachingAdminService teachingAdmin;

    public CounselorService(StudentQueryService students, GradeQueryService grades,
                            TeachingAdminService teachingAdmin) {
        this.students = students;
        this.grades = grades;
        this.teachingAdmin = teachingAdmin;
    }

    public Map<String, Object> options(CurrentUser counselor) {
        requireCounselor(counselor);
        return teachingAdmin.options(counselor);
    }

    public Map<String, Object> students(CurrentUser counselor, int page, int pageSize,
                                        String keyword, Long classId) {
        requireCounselor(counselor);
        return students.students(counselor, page, pageSize, keyword, classId);
    }

    public Map<String, Object> gradePage(CurrentUser counselor, Long studentId, Long termId,
                                         Long classId, Long courseId, BigDecimal scoreMin,
                                         BigDecimal scoreMax, String keyword, int page, int pageSize) {
        requireCounselor(counselor);
        return grades.gradePage(counselor, studentId, termId, classId, courseId,
                scoreMin, scoreMax, keyword, page, pageSize);
    }

    public Map<String, Object> studentGradeDetail(CurrentUser counselor, Long studentId,
                                                   Long termId, Long courseId) {
        requireCounselor(counselor);
        return grades.studentGradeDetail(counselor, studentId, termId, courseId);
    }

    public Map<String, Object> analyticsOverview(CurrentUser counselor, Long termId,
                                                  Long classId, Long courseId) {
        requireCounselor(counselor);
        return grades.analyticsOverview(counselor, termId, classId, courseId);
    }

    public List<Map<String, Object>> rankings(CurrentUser counselor, long classId, long termId) {
        requireCounselor(counselor);
        return grades.rankings(counselor, classId, termId);
    }

    public List<Map<String, Object>> allTermRankings(CurrentUser counselor, long classId) {
        requireCounselor(counselor);
        return grades.allTermRankings(counselor, classId);
    }

    private static void requireCounselor(CurrentUser user) {
        if (user == null || !"COUNSELOR".equals(user.role())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_REQUIRED", "仅辅导员可访问此工作流");
        }
    }
}
