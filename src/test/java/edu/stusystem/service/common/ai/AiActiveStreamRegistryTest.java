package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AiActiveStreamRegistryTest {
    @Test
    void capsOneActiveRequestPerAccountAndReleasesSlot() {
        var registry = new AiActiveStreamRegistry();
        var lease = registry.acquire(7, "request-1");
        assertThat(assertThrows(ApiException.class, () -> registry.acquire(7, "request-2")).code())
                .isEqualTo("AI_RATE_LIMITED");
        lease.close();
        try (var next = registry.acquire(7, "request-2")) {
            assertThat(next).isNotNull();
        }
    }

    @Test
    void cancelOnlyMatchesOwnerRequestAndSupportsCancelBeforeBinding() {
        var registry = new AiActiveStreamRegistry();
        var lease = registry.acquire(7, "request-1");
        assertThat(registry.cancel(8, "request-1")).isFalse();
        assertThat(registry.cancel(7, "request-2")).isFalse();
        assertThat(registry.cancel(7, "request-1")).isTrue();
        var calls = new AtomicInteger();
        lease.onCancel(calls::incrementAndGet);
        assertThat(registry.cancel(7, "request-1")).isTrue();
        assertThat(calls).hasValue(1);
        lease.close();
    }

    @Test
    void conversationDeletionCanCancelOnlyItsOwnInFlightLease() {
        var registry = new AiActiveStreamRegistry();
        UUID firstConversation = UUID.randomUUID();
        UUID secondConversation = UUID.randomUUID();
        var lease = registry.acquire(7, "request-1", firstConversation);
        var calls = new AtomicInteger();
        lease.onCancel(calls::incrementAndGet);

        assertThat(registry.cancelConversation(8, firstConversation)).isZero();
        assertThat(registry.cancelConversation(7, secondConversation)).isZero();
        assertThat(calls).hasValue(0);
        assertThat(registry.cancelConversation(7, firstConversation)).isEqualTo(1);
        assertThat(registry.cancelConversation(7, firstConversation)).isEqualTo(1);
        assertThat(calls).hasValue(1);
        lease.close();
    }

    @Test
    void deletionWindowRejectsConcurrentAdmissionAndReleasesAfterward() throws Exception {
        var registry = new AiActiveStreamRegistry();
        UUID conversation = UUID.randomUUID();
        var deletion = registry.beginConversationDeletion(7, conversation);
        var started = new CountDownLatch(1);
        var done = new CountDownLatch(1);
        var failure = new AtomicReference<Throwable>();
        Thread contender = new Thread(() -> {
            started.countDown();
            try { registry.acquire(7, "during-delete", conversation); }
            catch (Throwable ex) { failure.set(ex); }
            finally { done.countDown(); }
        });
        contender.start();
        assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();
        assertThat(done.await(1, TimeUnit.SECONDS)).isTrue();
        assertThat(failure.get()).isInstanceOf(ApiException.class);
        assertThat(((ApiException) failure.get()).code()).isEqualTo("AI_CONVERSATION_UNAVAILABLE");
        deletion.close();
        try (var admitted = registry.acquire(7, "after-delete", conversation)) {
            assertThat(admitted).isNotNull();
        }
    }

    @Test
    void overlappingDeletionWindowsRemainClosedUntilTheLastOneEnds() {
        var registry = new AiActiveStreamRegistry();
        UUID conversation = UUID.randomUUID();
        var first = registry.beginConversationDeletion(7, conversation);
        var second = registry.beginConversationDeletion(7, conversation);
        first.close();
        assertThat(assertThrows(ApiException.class, () -> registry.acquire(7, "during-second-delete", conversation)).code())
                .isEqualTo("AI_CONVERSATION_UNAVAILABLE");
        second.close();
        try (var admitted = registry.acquire(7, "after-both-deletes", conversation)) {
            assertThat(admitted).isNotNull();
        }
    }

    @Test
    void slowCancellationDoesNotHoldTheAdmissionStripe() throws Exception {
        var registry = new AiActiveStreamRegistry();
        UUID conversation = UUID.randomUUID();
        var lease = registry.acquire(7, "slow-cancel", conversation);
        var cancellationEntered = new CountDownLatch(1);
        var releaseCancellation = new CountDownLatch(1);
        lease.onCancel(() -> {
            cancellationEntered.countDown();
            try { releaseCancellation.await(2, TimeUnit.SECONDS); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
        });
        var deletion = new AtomicReference<AiActiveStreamRegistry.Deletion>();
        Thread deleting = new Thread(() -> deletion.set(registry.beginConversationDeletion(7, conversation)));
        deleting.start();
        assertThat(cancellationEntered.await(1, TimeUnit.SECONDS)).isTrue();

        var admissionFinished = new CountDownLatch(1);
        var failure = new AtomicReference<Throwable>();
        Thread contender = new Thread(() -> {
            try { registry.acquire(7, "blocked-by-deletion", conversation); }
            catch (Throwable ex) { failure.set(ex); }
            finally { admissionFinished.countDown(); }
        });
        contender.start();
        assertThat(admissionFinished.await(1, TimeUnit.SECONDS)).isTrue();
        assertThat(failure.get()).isInstanceOf(ApiException.class);
        assertThat(((ApiException) failure.get()).code()).isEqualTo("AI_CONVERSATION_UNAVAILABLE");

        releaseCancellation.countDown();
        deleting.join(1000);
        assertThat(deleting.isAlive()).isFalse();
        deletion.get().close();
        lease.close();
    }
}
