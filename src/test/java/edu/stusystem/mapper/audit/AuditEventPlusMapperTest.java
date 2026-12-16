package edu.stusystem.mapper.audit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AuditEventPlusMapperTest {
    @Test
    void entityCarriesAllAuditColumns() {
        AuditEventEntity entity = new AuditEventEntity();
        entity.setActorId(7L);
        entity.setAction("LOGIN");
        entity.setOutcome("SUCCESS");
        entity.setTraceId("trace-1");

        assertEquals(7L, entity.getActorId());
        assertEquals("LOGIN", entity.getAction());
        assertEquals("SUCCESS", entity.getOutcome());
        assertEquals("trace-1", entity.getTraceId());
    }
}
