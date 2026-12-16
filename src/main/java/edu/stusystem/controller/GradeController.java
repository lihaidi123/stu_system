package edu.stusystem.controller;

import edu.stusystem.aop.Audited;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.counselor.CounselorService;
import edu.stusystem.service.common.grade.GradeQueryService;
import edu.stusystem.service.teacher.GradeService;
import edu.stusystem.service.teacher.GradeImportService;
import edu.stusystem.service.common.file.XlsxWorkbookWriter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class GradeController {
    private final GradeQueryService gradeQueries;
    private final GradeService grades;
    private final CounselorService counselors;
    private final GradeImportService imports;
    private final XlsxWorkbookWriter workbooks;

    public GradeController(GradeQueryService gradeQueries, GradeService grades,
                           GradeImportService imports, XlsxWorkbookWriter workbooks,
                           CounselorService counselors) {
        this.gradeQueries = gradeQueries;
        this.grades = grades;
        this.imports = imports;
        this.workbooks = workbooks;
        this.counselors = counselors;
    }

    @GetMapping("/grades")
    Object grades(@AuthenticationPrincipal CurrentUser user,
                  @RequestParam(required = false) Long studentId, @RequestParam(required = false) Long termId,
                  @RequestParam(required = false) Long classId, @RequestParam(required = false) Long courseId,
                  @RequestParam(required = false) BigDecimal scoreMin, @RequestParam(required = false) BigDecimal scoreMax,
                  @RequestParam(required = false) String keyword, @RequestParam(defaultValue = "1") int page,
                  @RequestParam(defaultValue = "20") int pageSize) {
        var result = "COUNSELOR".equals(user.role())
                ? counselors.gradePage(user, studentId, termId, classId, courseId,
                        scoreMin, scoreMax, keyword, page, pageSize)
                : gradeQueries.gradePage(user, studentId, termId, classId, courseId,
                        scoreMin, scoreMax, keyword, page, pageSize);
        return envelope(result);
    }

    @GetMapping("/grades/import-template")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    ResponseEntity<byte[]> importTemplate() {
        return xlsx("grades-import-template.xlsx", "成绩导入", List.of("学号", "课程名称", "学分", "考核性质", "学期编码", "成绩"), List.of());
    }

    @PostMapping(value = "/grades/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    Object importGrades(@AuthenticationPrincipal CurrentUser user, @RequestPart("file") MultipartFile file) {
        return envelope(imports.importGrades(user, file));
    }

    @GetMapping("/grades/export")
    @Audited(action = "GRADE_EXPORT", targetType = "grade_export")
    ResponseEntity<byte[]> exportGrades(@AuthenticationPrincipal CurrentUser user,
            @RequestParam(required = false) Long studentId, @RequestParam(required = false) Long termId,
            @RequestParam(required = false) Long classId, @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) BigDecimal scoreMin, @RequestParam(required = false) BigDecimal scoreMax,
            @RequestParam(required = false) String keyword) {
        var rows = gradeQueries.gradeExportRows(user, studentId, termId, classId, courseId, scoreMin, scoreMax, keyword)
                .stream().map(row -> List.of(text(row.get("student_no")), text(row.get("full_name")),
                        text(row.get("course_name")), text(row.get("term_name")), text(row.get("credits_snapshot")),
                        "EXAM".equals(row.get("assessment_type")) ? "考试" : "考查", text(row.get("score_value")),
                        text(row.get("grade_point")))).toList();
        return xlsx("grades.xlsx", "成绩", List.of("学号", "姓名", "课程名称", "学期", "学分", "考核性质", "成绩", "GPA"), rows);
    }

    @PostMapping("/grades") Object addGrade(@AuthenticationPrincipal CurrentUser user, @RequestBody Map<String,Object> body) { return envelope(grades.addGrade(user, body)); }
    @PostMapping("/grades/batch") Object addGradesBatch(@AuthenticationPrincipal CurrentUser user, @RequestBody List<Map<String,Object>> items) { return envelope(grades.addGradesBatch(user, items)); }
    @PatchMapping("/grades/{id}") Object updateGrade(@AuthenticationPrincipal CurrentUser user, @PathVariable long id, @RequestBody Map<String,Object> body) { return envelope(grades.updateGrade(user, id, body)); }
    @DeleteMapping("/grades/{id}") Object deleteGrade(@AuthenticationPrincipal CurrentUser user, @PathVariable long id, @RequestParam long version) { return envelope(grades.deleteGrade(user, id, version)); }
    @GetMapping("/classes/{classId}/rankings") Object rankings(@AuthenticationPrincipal CurrentUser user, @PathVariable long classId, @RequestParam long termId) {
        return envelope("COUNSELOR".equals(user.role())
                ? counselors.rankings(user, classId, termId)
                : gradeQueries.rankings(user, classId, termId));
    }
    @GetMapping("/classes/{classId}/rankings/all-terms") Object allTermRankings(@AuthenticationPrincipal CurrentUser user, @PathVariable long classId) {
        return envelope("COUNSELOR".equals(user.role())
                ? counselors.allTermRankings(user, classId)
                : gradeQueries.allTermRankings(user, classId));
    }

    private ResponseEntity<byte[]> xlsx(String filename, String sheet, List<String> headers, List<List<String>> rows) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
                .body(workbooks.write(sheet, headers, rows));
    }

    private static Object envelope(Object data) { return Map.of("success", true, "data", data); }
    private static String text(Object value) { return value == null ? "" : value.toString(); }
}
