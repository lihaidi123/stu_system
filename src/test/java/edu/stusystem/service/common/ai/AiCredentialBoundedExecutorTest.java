package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.service.common.identity.IdentityService;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.dao.DataAccessResourceFailureException;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class AiCredentialBoundedExecutorTest {
    private static final CurrentUser USER = new CurrentUser(12, "u", "User", "TEACHER", 4, null);
    private final IdentityService identity = mock(IdentityService.class);
    private ThreadPoolTaskExecutor workers;
    private ThreadPoolTaskScheduler scheduler;
    private AiCredentialBoundedExecutor guarded;
    private final AtomicBoolean valid = new AtomicBoolean(true);

    @BeforeEach
    void startExecutors() {
        when(identity.currentCredential(12, 4, "TEACHER", "synthetic-jti"))
                .thenAnswer(ignored -> valid.get() ? USER : null);
        workers = new ThreadPoolTaskExecutor();
        workers.setCorePoolSize(1);
        workers.setMaxPoolSize(1);
        workers.setQueueCapacity(1);
        workers.setThreadNamePrefix("test-ai-worker-");
        workers.initialize();
        scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("test-ai-watch-");
        scheduler.initialize();
        guarded = new AiCredentialBoundedExecutor(identity, workers, scheduler, Duration.ofMillis(30));
    }

    @AfterEach
    void stopExecutors() {
        workers.shutdown();
        scheduler.shutdown();
    }

    @Test
    void revocationDuringLongRunningWorkCancelsItWithinTheCheckInterval() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        var future = guarded.submit(reference(), () -> {
            started.countDown();
            try { new CountDownLatch(1).await(); }
            catch (InterruptedException cancelled) { interrupted.countDown(); throw cancelled; }
            return "must not escape";
        });
        assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();
        valid.set(false);
        ExecutionException failure = assertThrows(ExecutionException.class, () -> future.get(1, TimeUnit.SECONDS));
        assertThat(failure.getCause()).isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).status().value()).isEqualTo(401);
        assertThat(interrupted.await(1, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void credentialIsCheckedAgainBeforeReturningCompletedWork() {
        var result = guarded.submit(reference(), () -> {
            valid.set(false);
            return "unsafe late result";
        });
        ExecutionException failure = assertThrows(ExecutionException.class, () -> result.get(1, TimeUnit.SECONDS));
        assertThat(failure.getCause()).isInstanceOf(ApiException.class);
    }

    @Test
    void stateLookupFailureRejectsSubmission() {
        when(identity.currentCredential(12, 4, "TEACHER", "synthetic-jti"))
                .thenThrow(new DataAccessResourceFailureException("synthetic outage"));
        var failure = assertThrows(ApiException.class, () -> guarded.submit(reference(), () -> "no"));
        assertThat(failure.code()).isEqualTo("AUTH_STATE_UNAVAILABLE");
    }

    @Test
    void taskDeadlineCancelsWorkAndReturnsStableTimeout() throws Exception {
        var shortDeadline = new AiCredentialBoundedExecutor(identity, workers, scheduler,
                Duration.ofMillis(30), Duration.ofMillis(80));
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        var future = shortDeadline.submit(reference(), () -> {
            started.countDown();
            try { new CountDownLatch(1).await(); }
            catch (InterruptedException cancelled) { interrupted.countDown(); throw cancelled; }
            return "late";
        });
        assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();
        ExecutionException failure = assertThrows(ExecutionException.class, () -> future.get(1, TimeUnit.SECONDS));
        assertThat(failure.getCause()).isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).code()).isEqualTo("AI_TOOL_TIMEOUT");
        assertThat(interrupted.await(1, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void rejectsWorkWhenBoundedWorkerAndQueueAreFull() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        var running = guarded.submit(reference(), () -> { started.countDown(); release.await(); return "done"; });
        assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();
        var queued = guarded.submit(reference(), () -> "queued");
        try {
            ApiException failure = assertThrows(ApiException.class, () -> guarded.submit(reference(), () -> "rejected"));
            assertThat(failure.code()).isEqualTo("AI_RATE_LIMITED");
        } finally {
            release.countDown();
        }
        assertThat(running.get(1, TimeUnit.SECONDS)).isEqualTo("done");
        assertThat(queued.get(1, TimeUnit.SECONDS)).isEqualTo("queued");
    }

    private static AiCredentialReference reference() {
        var claims = Jwts.claims().subject("12").id("synthetic-jti").issuedAt(new Date())
                .expiration(Date.from(Instant.now().plusSeconds(3600))).add("role", "TEACHER")
                .add("version", 4).build();
        return AiCredentialReference.fromAuthenticatedClaims(USER, claims);
    }
}
