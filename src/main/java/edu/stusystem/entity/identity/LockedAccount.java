package edu.stusystem.entity.identity;

public record LockedAccount(long id, String role, String status, String username,
                            Long studentId, String email, String phone) {
}
