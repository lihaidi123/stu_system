package edu.stusystem.entity.identity;

public record AccountLogin(long id, String username, String passwordHash, String realName,
                           String role, String status, long authVersion, Long studentId) {
}
