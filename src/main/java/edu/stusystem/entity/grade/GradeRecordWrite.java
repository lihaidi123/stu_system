package edu.stusystem.entity.grade;

import java.math.BigDecimal;

public record GradeRecordWrite(long studentId, long courseId, long termId, BigDecimal creditsSnapshot,
                               String assessmentType, BigDecimal score, BigDecimal gradePoint) {
}
