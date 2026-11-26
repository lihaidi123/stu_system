package edu.stusystem.mapper.audit;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAuditEventMapper implements AuditEventMapper {
    private final JdbcTemplate jdbc;

    public JdbcAuditEventMapper(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(AuditEvent event) {
        jdbc.update("INSERT INTO audit_event(actor_id,actor_name,role,action,target_type,target_id,outcome,error_code,trace_id) VALUES(?,?,?,?,?,?,?,?,?)",
                event.actorId(), event.actorName(), event.role(), event.action(), event.targetType(),
                event.targetId(), event.outcome(), event.errorCode(), event.traceId());
    }
}
