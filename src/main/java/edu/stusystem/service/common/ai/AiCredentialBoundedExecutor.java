package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.service.common.identity.IdentityService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class AiCredentialBoundedExecutor {
    private static final Duration CHECK_INTERVAL = Duration.ofSeconds(2);
    private static final Duration MAX_RUNTIME = Duration.ofSeconds(60);
    private final IdentityService identity;
    private final ThreadPoolTaskExecutor workers;
    private final ThreadPoolTaskScheduler scheduler;
    private final Duration checkInterval;
    private final Duration maxRuntime;

    @Autowired
    public AiCredentialBoundedExecutor(IdentityService identity, ThreadPoolTaskExecutor aiWorkerExecutor,
            ThreadPoolTaskScheduler aiCredentialScheduler) {
        this(identity, aiWorkerExecutor, aiCredentialScheduler, CHECK_INTERVAL, MAX_RUNTIME);
    }

    AiCredentialBoundedExecutor(IdentityService identity, ThreadPoolTaskExecutor workers,
            ThreadPoolTaskScheduler scheduler, Duration checkInterval) {
        this(identity, workers, scheduler, checkInterval, MAX_RUNTIME);
    }

    AiCredentialBoundedExecutor(IdentityService identity, ThreadPoolTaskExecutor workers,
            ThreadPoolTaskScheduler scheduler, Duration checkInterval, Duration maxRuntime) {
        this.identity = identity;
        this.workers = workers;
        this.scheduler = scheduler;
        this.checkInterval = checkInterval;
        this.maxRuntime = maxRuntime;
    }

    public <T> CompletableFuture<T> submit(AiCredentialReference credential, Callable<T> work) {
        requireCurrent(credential);
        var result = new CompletableFuture<T>();
        var worker = new AtomicReference<Future<?>>();
        var monitor = new AtomicReference<ScheduledFuture<?>>();
        var timeout = new AtomicReference<ScheduledFuture<?>>();

        Runnable stop = () -> {
            ScheduledFuture<?> check = monitor.get();
            if (check != null) check.cancel(false);
            ScheduledFuture<?> deadline = timeout.get();
            if (deadline != null) deadline.cancel(false);
            Future<?> task = worker.get();
            if (task != null) task.cancel(true);
        };

        try {
            monitor.set(scheduler.scheduleAtFixedRate(() -> {
                try {
                    requireCurrent(credential);
                } catch (RuntimeException rejected) {
                    if (result.completeExceptionally(rejected)) cancelWorker(worker);
                }
            }, Instant.now().plus(checkInterval), checkInterval));
            timeout.set(scheduler.schedule(() -> {
                var error = new ApiException(HttpStatus.GATEWAY_TIMEOUT, "AI_TOOL_TIMEOUT", "AI 请求超时");
                if (result.completeExceptionally(error)) cancelWorker(worker);
            }, Instant.now().plus(maxRuntime)));
            worker.set(workers.submit(() -> {
                try {
                    requireCurrent(credential);
                    T value = work.call();
                    requireCurrent(credential);
                    result.complete(value);
                } catch (Exception failure) {
                    result.completeExceptionally(failure);
                } catch (Error failure) {
                    result.completeExceptionally(failure);
                    throw failure;
                }
            }));
            if (result.isDone()) cancelWorker(worker);
        } catch (RejectedExecutionException rejected) {
            stop.run();
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "AI_RATE_LIMITED", "AI 当前繁忙，请稍后重试");
        } catch (RuntimeException unavailable) {
            stop.run();
            throw unavailable;
        }

        result.whenComplete((value, failure) -> {
            ScheduledFuture<?> check = monitor.get();
            if (check != null) check.cancel(false);
            ScheduledFuture<?> deadline = timeout.get();
            if (deadline != null) deadline.cancel(false);
            if (result.isCancelled()) cancelWorker(worker);
        });
        return result;
    }

    public void verifyCurrent(AiCredentialReference credential) {
        requireCurrent(credential);
    }

    private void requireCurrent(AiCredentialReference credential) {
        try {
            if (credential == null || !credential.isCurrent(identity, Instant.now())) throw unauthorized();
        } catch (DataAccessException failure) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_STATE_UNAVAILABLE", "认证状态暂不可用");
        }
    }

    private static void cancelWorker(AtomicReference<Future<?>> worker) {
        Future<?> task = worker.get();
        if (task != null) task.cancel(true);
    }

    private static ApiException unauthorized() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "登录信息无效或账户暂不可用");
    }
}
