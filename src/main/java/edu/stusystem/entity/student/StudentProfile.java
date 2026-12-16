package edu.stusystem.entity.student;

public record StudentProfile(long id, String studentNo, String fullName, String gender,
                             long departmentId, long classId, String major, Long accountId) {
}
