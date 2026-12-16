package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class AiActiveStreamRegistry {
    private final ConcurrentHashMap<Long, Lease> activeByAccount = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<ConversationKey, AtomicInteger> deletingConversations = new ConcurrentHashMap<>();
    private final Object[] admissionLocks = createAdmissionLocks();

    public Lease acquire(long accountId, String clientRequestId) {
        return acquire(accountId, clientRequestId, null);
    }

    public Lease acquire(long accountId, String clientRequestId, UUID conversationId) {
        var lease = new Lease(accountId, clientRequestId, conversationId);
        synchronized (lock(accountId, conversationId)) {
            if (conversationId != null && deletingConversations.containsKey(new ConversationKey(accountId, conversationId))) {
                throw unavailable();
            }
            if (activeByAccount.putIfAbsent(accountId, lease) != null) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "AI_RATE_LIMITED", "当前账户已有进行中的 AI 请求");
            }
        }
        return lease;
    }

    public Deletion beginConversationDeletion(long accountId, UUID conversationId) {
        ConversationKey key = new ConversationKey(accountId, conversationId);
        Lease lease;
        synchronized (lock(accountId, conversationId)) {
            deletingConversations.computeIfAbsent(key, ignored -> new AtomicInteger()).incrementAndGet();
            lease = activeByAccount.get(accountId);
        }
        // Keep synchronous provider/DB cancellation work outside the admission stripe.
        if (lease != null && conversationId.equals(lease.conversationId)) lease.cancel();
        AtomicBoolean closed = new AtomicBoolean();
        return () -> {
            if (!closed.compareAndSet(false, true)) return;
            synchronized (lock(accountId, conversationId)) {
                deletingConversations.computeIfPresent(key, (ignored, count) -> count.decrementAndGet() == 0 ? null : count);
            }
        };
    }

    private Object lock(long accountId, UUID conversationId) {
        if (conversationId == null) return activeByAccount;
        int hash = new ConversationKey(accountId, conversationId).hashCode();
        return admissionLocks[(hash & Integer.MAX_VALUE) % admissionLocks.length];
    }

    private static Object[] createAdmissionLocks() {
        Object[] locks = new Object[256];
        for (int i = 0; i < locks.length; i++) locks[i] = new Object();
        return locks;
    }

    private ApiException unavailable() {
        return new ApiException(HttpStatus.NOT_FOUND, "AI_CONVERSATION_UNAVAILABLE", "会话不存在或不可访问");
    }

    private record ConversationKey(long accountId, UUID conversationId) { }
    @FunctionalInterface public interface Deletion extends AutoCloseable { @Override void close(); }

    public boolean cancel(long accountId, String clientRequestId) {
        Lease lease = activeByAccount.get(accountId);
        if (lease == null || !lease.clientRequestId.equals(clientRequestId)) return false;
        lease.cancel();
        return true;
    }

    public int cancelConversation(long accountId, UUID conversationId) {
        Lease lease = activeByAccount.get(accountId);
        if (lease == null || conversationId == null || !conversationId.equals(lease.conversationId)) return 0;
        lease.cancel();
        return 1;
    }

    public final class Lease implements AutoCloseable {
        private final long accountId;
        private final String clientRequestId;
        private final UUID conversationId;
        private final AtomicReference<Runnable> cancellation = new AtomicReference<>();
        private final AtomicBoolean cancellationRequested = new AtomicBoolean();
        private final AtomicBoolean cancellationInvoked = new AtomicBoolean();
        private final AtomicBoolean closed = new AtomicBoolean();

        private Lease(long accountId, String clientRequestId, UUID conversationId) {
            this.accountId = accountId;
            this.clientRequestId = clientRequestId;
            this.conversationId = conversationId;
        }

        public void onCancel(Runnable cancelAction) {
            if (!cancellation.compareAndSet(null, cancelAction)) throw new IllegalStateException("Cancellation action already registered");
            if (cancellationRequested.get()) invokeCancellation(cancelAction);
        }

        public void cancel() {
            cancellationRequested.set(true);
            Runnable cancelAction = cancellation.get();
            if (cancelAction != null) invokeCancellation(cancelAction);
        }

        private void invokeCancellation(Runnable action) {
            if (cancellationInvoked.compareAndSet(false, true)) action.run();
        }

        @Override public void close() {
            if (closed.compareAndSet(false, true)) activeByAccount.remove(accountId, this);
        }
    }
}
