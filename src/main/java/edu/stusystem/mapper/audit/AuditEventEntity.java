package edu.stusystem.mapper.audit;

import lombok.Data;

@Data
public class AuditEventEntity {
    private Long actorId;
    private String actorName;
    private String role;
    private String action;
    private String targetType;
    private String targetId;
    private String outcome;
    private String errorCode;
    private String traceId;
}
