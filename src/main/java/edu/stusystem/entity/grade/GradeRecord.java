package edu.stusystem.entity.grade;

import java.math.BigDecimal;

public record GradeRecord(
        long id,
        long studentId,
        long courseId,
        long termId,
        BigDecimal creditsSnapshot,
        String assessmentType,
        BigDecimal score,
        BigDecimal gradePoint,
        long version) {
}
