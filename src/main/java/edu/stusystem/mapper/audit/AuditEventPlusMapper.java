package edu.stusystem.mapper.audit;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AuditEventPlusMapper {
    @Insert("INSERT INTO audit_event(actor_id,actor_name,role,action,target_type,target_id,outcome,error_code,trace_id) VALUES(#{actorId},#{actorName},#{role},#{action},#{targetType},#{targetId},#{outcome},#{errorCode},#{traceId})")
    int insert(AuditEventEntity event);
}
