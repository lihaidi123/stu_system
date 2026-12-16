package edu.stusystem.service.teacher;

import java.util.Map;

public record GradeMutationPreview(String operation, Long gradeId, Long expectedVersion,
        Long oldClassId, Long newClassId, Long oldTermId, Long newTermId,
        Map<String, Object> before, Map<String, Object> after) {
}
