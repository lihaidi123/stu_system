package edu.stusystem.service.common.audit;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.mapper.audit.AuditEventMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {
    private final AuditEventMapper mapper;
    public AuditService(AuditEventMapper mapper){this.mapper=mapper;}

    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public void record(CurrentUser actor,String action,String targetType,String targetId,String outcome,String errorCode,String traceId){
        mapper.insert(new AuditEventMapper.AuditEvent(
                actor==null?null:actor.id(), actor==null?null:actor.realName(), actor==null?null:actor.role(),
                action, targetType, targetId, outcome, errorCode, traceId));
    }
}
