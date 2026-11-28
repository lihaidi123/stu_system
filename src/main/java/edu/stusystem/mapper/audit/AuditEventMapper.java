package edu.stusystem.mapper.audit;

public interface AuditEventMapper {
    void insert(AuditEvent event);

    record AuditEvent(Long actorId, String actorName, String role, String action,
                      String targetType, String targetId, String outcome,
                      String errorCode, String traceId) { }
}
