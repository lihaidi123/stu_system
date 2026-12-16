package edu.stusystem.aop;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.service.common.audit.AuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AuditPersistenceFailureTest {
    private static final String PASSWORD_SENTINEL = "PasswordSentinel!839";
    private static final String BEARER_SENTINEL = "Bearer.secret-sentinel-492";
    private static final CurrentUser ACTOR = new CurrentUser(77, "audit-probe", "Synthetic Probe", "ADMIN", 0, null);

    private final AuditService audit = mock(AuditService.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final Logger aspectLogger = (Logger) LoggerFactory.getLogger(AuditAspect.class);
    private AuditedProbeService auditedService;

    @BeforeEach
    void createSpringAuditedProxyAndCaptureAspectLog() {
        var factory = new AspectJProxyFactory(new AuditedProbeService());
        factory.setProxyTargetClass(true);
        factory.addAspect(new AuditAspect(audit));
        auditedService = factory.getProxy();

        appender.start();
        aspectLogger.addAppender(appender);
    }

    @AfterEach
    void detachLogCapture() {
        aspectLogger.detachAppender(appender);
        appender.stop();
    }

    @Test
    void auditStoreFailureDoesNotReplaceBusinessSuccessAndLogsNoSensitiveDetails() {
        var auditFailure = new DataAccessResourceFailureException(
                "database credentials contain " + PASSWORD_SENTINEL + " and request used " + BEARER_SENTINEL);
        doThrow(auditFailure).when(audit).record(eq(ACTOR), eq("AUDIT_PERSISTENCE_PROBE"), eq("test"), eq("target-77"),
                eq("SUCCESS"), eq(null), org.mockito.ArgumentMatchers.anyString());

        assertEquals("business-result", auditedService.succeed(ACTOR, "target-77", PASSWORD_SENTINEL, BEARER_SENTINEL));

        verify(audit).record(eq(ACTOR), eq("AUDIT_PERSISTENCE_PROBE"), eq("test"), eq("target-77"),
                eq("SUCCESS"), eq(null), org.mockito.ArgumentMatchers.anyString());
        assertSanitizedAuditFailureLog("SUCCESS", auditFailure);
    }

    @Test
    void auditStoreFailureDoesNotReplaceOriginalBusinessExceptionAndLogsNoSensitiveDetails() {
        var auditFailure = new DataAccessResourceFailureException(
                "database credentials contain " + PASSWORD_SENTINEL + " and request used " + BEARER_SENTINEL);
        var businessFailure = new ApiException(HttpStatus.CONFLICT, "PROBE_CONFLICT", "Original business failure");
        doThrow(auditFailure).when(audit).record(eq(ACTOR), eq("AUDIT_PERSISTENCE_PROBE"), eq("test"), eq("target-77"),
                eq("FAILURE"), eq("PROBE_CONFLICT"), org.mockito.ArgumentMatchers.anyString());

        ApiException propagated = assertThrows(ApiException.class,
                () -> auditedService.fail(ACTOR, "target-77", PASSWORD_SENTINEL, BEARER_SENTINEL, businessFailure));

        assertSame(businessFailure, propagated);
        verify(audit).record(eq(ACTOR), eq("AUDIT_PERSISTENCE_PROBE"), eq("test"), eq("target-77"),
                eq("FAILURE"), eq("PROBE_CONFLICT"), org.mockito.ArgumentMatchers.anyString());
        assertSanitizedAuditFailureLog("FAILURE", auditFailure);
    }

    private void assertSanitizedAuditFailureLog(String outcome, DataAccessResourceFailureException auditFailure) {
        assertEquals(1, appender.list.size());
        ILoggingEvent event = appender.list.getFirst();
        assertTrue(event.getFormattedMessage().contains("AUDIT_PERSISTENCE_PROBE"));
        assertTrue(event.getFormattedMessage().contains(outcome));
        assertTrue(event.getFormattedMessage().contains(DataAccessResourceFailureException.class.getSimpleName()));
        assertTrue(!event.getFormattedMessage().contains(PASSWORD_SENTINEL));
        assertTrue(!event.getFormattedMessage().contains(BEARER_SENTINEL));
        assertTrue(!event.getFormattedMessage().contains(auditFailure.getMessage()));
        assertEquals(null, event.getThrowableProxy(), "audit persistence exception must not be attached to the log event");
    }

    public static class AuditedProbeService {
        @Audited(action = "AUDIT_PERSISTENCE_PROBE", targetType = "test", targetIdArgument = 1)
        public String succeed(CurrentUser actor, String targetId, String password, String bearerToken) {
            return "business-result";
        }

        @Audited(action = "AUDIT_PERSISTENCE_PROBE", targetType = "test", targetIdArgument = 1)
        public String fail(CurrentUser actor, String targetId, String password, String bearerToken, ApiException failure) {
            throw failure;
        }
    }
}
