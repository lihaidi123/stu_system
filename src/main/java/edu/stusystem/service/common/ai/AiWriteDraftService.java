package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.aop.Audited;
import edu.stusystem.entity.ai.AiConfirmation;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.entity.ai.AiWriteDraft;
import edu.stusystem.mapper.ai.AiWriteDraftRepository;
import edu.stusystem.service.common.identity.SensitivePasswordVerificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

@Service
public class AiWriteDraftService {
    private static final Duration DRAFT_TTL = Duration.ofMinutes(5);
    private static final Duration CONFIRMATION_TTL = Duration.ofMinutes(1);
    private final AiCredentialBoundedExecutor credentials;
    private final SensitivePasswordVerificationService passwords;
    private final AiWriteDraftRepository repository;
    private final AiConversationService conversations;
    private final AiWriteDraftSupport support;
    private final AiWriteExecutionTransaction executions;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    @Autowired
    public AiWriteDraftService(AiCredentialBoundedExecutor credentials,
            SensitivePasswordVerificationService passwords, AiWriteDraftRepository repository,
            AiConversationService conversations, AiWriteDraftSupport support,
            AiWriteExecutionTransaction executions) {
        this(credentials, passwords, repository, conversations, support, executions, Clock.systemUTC());
    }

    AiWriteDraftService(AiCredentialBoundedExecutor credentials, SensitivePasswordVerificationService passwords,
            AiWriteDraftRepository repository, AiConversationService conversations, AiWriteDraftSupport support,
            AiWriteExecutionTransaction executions, Clock clock) {
        this.credentials = credentials;
        this.passwords = passwords;
        this.repository = repository;
        this.conversations = conversations;
        this.support = support;
        this.executions = executions;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Audited(action = "AI_WRITE_DRAFT_PREPARE", targetType = "ai_write_draft")
    public Map<String, Object> prepare(CurrentUser actor, AiCredentialReference credential, UUID conversationId,
            String operation, Map<String, ?> payload) {
        requireOperationWriter(actor, operation);
        credentials.verifyCurrent(credential);
        conversations.verifyConversation(actor, credential, conversationId);
        var prepared = support.prepare(actor, operation, payload);
        Instant now = clock.instant();
        AiWriteDraft draft = new AiWriteDraft(UUID.randomUUID(), actor.id(), actor.authVersion(),
                credential.credentialFingerprint(), conversationId, prepared.operation(), prepared.canonicalPayload(),
                prepared.previewPayload(), prepared.digest(), "PREPARED", now, now.plus(DRAFT_TTL));
        repository.insertDraft(draft);
        return support.preview(draft);
    }

    public Map<String, Object> get(CurrentUser actor, AiCredentialReference credential, UUID draftId) {
        credentials.verifyCurrent(credential);
        AiWriteDraft draft = owned(actor, credential, draftId);
        requireOperationWriter(actor, draft.operation());
        conversations.verifyConversation(actor, credential, draft.conversationId());
        if (!draft.expiresAt().isAfter(clock.instant()) || !java.util.List.of("PREPARED", "CONFIRMED").contains(draft.state())) {
            throw unavailable();
        }
        support.revalidate(actor, draft);
        return support.preview(draft);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Audited(action = "AI_WRITE_DRAFT_DETAILS", targetType = "ai_write_draft", targetIdArgument = 2)
    public Map<String, Object> completeDetails(CurrentUser actor, AiCredentialReference credential,
            UUID draftId, Map<String, ?> details) {
        credentials.verifyCurrent(credential);
        AiWriteDraft draft = repository.lockOwnedDraft(draftId, actor == null ? -1 : actor.id())
                .orElseThrow(AiWriteDraftService::unavailable);
        requireOperationWriter(actor, draft.operation());
        if (!"PREPARED".equals(draft.state()) || !draft.expiresAt().isAfter(clock.instant())) throw unavailable();
        conversations.verifyConversation(actor, credential, draft.conversationId());
        var updated = support.completeDetails(actor, draft, details);
        credentials.verifyCurrent(credential);
        if (repository.updatePreparedDraft(draft.id(), updated.canonicalPayload(), updated.previewPayload(), updated.digest()) != 1) {
            throw new ApiException(HttpStatus.CONFLICT, "AI_WRITE_DRAFT_STALE", "变更草稿已变化，请重新准备");
        }
        AiWriteDraft refreshed = new AiWriteDraft(draft.id(), draft.ownerAccountId(), draft.authVersion(),
                draft.credentialFingerprint(), draft.conversationId(), draft.operation(), updated.canonicalPayload(),
                updated.previewPayload(), updated.digest(), draft.state(), draft.createdAt(), draft.expiresAt());
        return support.preview(refreshed);
    }

    public java.util.List<Map<String, Object>> listForConversation(CurrentUser actor,
            AiCredentialReference credential, UUID conversationId) {
        if (actor == null) throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "登录信息无效或账户暂不可用");
        if (!java.util.List.of("ADMIN", "TEACHER").contains(actor.role())) return java.util.List.of();
        credentials.verifyCurrent(credential);
        conversations.verifyConversation(actor, credential, conversationId);
        var result = new java.util.ArrayList<Map<String, Object>>();
        for (AiWriteDraft draft : repository.findActiveDrafts(conversationId, actor.id(), clock.instant())) {
            if (draft.authVersion() != actor.authVersion()) continue;
            try {
                support.revalidate(actor, draft);
                result.add(support.preview(draft));
            } catch (ApiException staleOrOutOfScope) {
                credentials.verifyCurrent(credential);
                // Current authorization and version checks failed; never restore stored preview facts.
            }
        }
        return java.util.List.copyOf(result);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Audited(action = "AI_WRITE_CONFIRM", targetType = "ai_write_draft", targetIdArgument = 2)
    public Map<String, Object> confirm(CurrentUser actor, AiCredentialReference credential,
                                       UUID draftId, String currentPassword) {
        credentials.verifyCurrent(credential);
        AiWriteDraft draft = repository.lockOwnedDraft(draftId, actor.id())
                .orElseThrow(AiWriteDraftService::unavailable);
        requireOperationWriter(actor, draft.operation());
        if (draft.authVersion() != actor.authVersion() || !draft.expiresAt().isAfter(clock.instant())
                || !java.util.List.of("PREPARED", "CONFIRMED").contains(draft.state())) throw unavailable();
        conversations.verifyConversation(actor, credential, draft.conversationId());
        ensureComplete(support.revalidate(actor, draft));
        passwords.verify(actor, currentPassword);
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = clock.instant();
        Instant expires = now.plus(CONFIRMATION_TTL).isBefore(draft.expiresAt()) ? now.plus(CONFIRMATION_TTL) : draft.expiresAt();
        repository.invalidateActiveConfirmations(draft.id());
        repository.insertConfirmation(new AiConfirmation(UUID.randomUUID(), draft.id(), actor.id(), actor.authVersion(),
                credential.credentialFingerprint(), draft.digest(), hash(token), "ACTIVE", now, expires, null, null));
        if ("PREPARED".equals(draft.state()) && repository.setDraftState(draft.id(), "PREPARED", "CONFIRMED") != 1) {
            throw new ApiException(HttpStatus.CONFLICT, "AI_WRITE_DRAFT_STALE", "变更草稿已变化，请重新准备");
        }
        AiWriteDraft confirmedDraft = repository.findOwnedDraft(draft.id(), actor.id())
                .orElseThrow(AiWriteDraftService::unavailable);
        var result = new java.util.LinkedHashMap<String, Object>(support.preview(confirmedDraft));
        result.put("confirmationToken", token);
        result.put("expiresAt", expires.toString());
        return Map.copyOf(result);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Audited(action = "AI_WRITE_DRAFT_CANCEL", targetType = "ai_write_draft", targetIdArgument = 2)
    public Map<String, Object> cancel(CurrentUser actor, AiCredentialReference credential, UUID draftId) {
        credentials.verifyCurrent(credential);
        AiWriteDraft draft = repository.lockOwnedDraft(draftId, actor.id())
                .orElseThrow(AiWriteDraftService::unavailable);
        requireOperationWriter(actor, draft.operation());
        conversations.verifyConversation(actor, credential, draft.conversationId());
        if ("CANCELLED".equals(draft.state())) return cancelled(draft.id());
        if ("EXECUTED".equals(draft.state())) {
            throw new ApiException(HttpStatus.CONFLICT, "AI_WRITE_DRAFT_NOT_CANCELLABLE", "变更已执行，不能取消");
        }
        if (!java.util.List.of("PREPARED", "CONFIRMED").contains(draft.state())) throw unavailable();
        if (!repository.cancelDraft(draft.id(), actor.id())) {
            AiWriteDraft current = repository.findOwnedDraft(draft.id(), actor.id())
                    .orElseThrow(AiWriteDraftService::unavailable);
            if ("CANCELLED".equals(current.state())) return cancelled(current.id());
            throw unavailable();
        }
        repository.invalidateActiveConfirmations(draft.id());
        credentials.verifyCurrent(credential);
        return cancelled(draft.id());
    }

    private static Map<String, Object> cancelled(UUID draftId) {
        return Map.of("draftId", draftId.toString(), "state", "CANCELLED", "cancelled", true);
    }

    @Audited(action = "AI_WRITE_EXECUTE", targetType = "ai_write_draft", targetIdArgument = 2)
    public Map<String, Object> execute(CurrentUser actor, AiCredentialReference credential,
            UUID draftId, String confirmationToken, String requestId) {
        return execute(actor, credential, draftId, confirmationToken, requestId, null);
    }

    @Audited(action = "AI_WRITE_EXECUTE", targetType = "ai_write_draft", targetIdArgument = 2)
    public Map<String, Object> execute(CurrentUser actor, AiCredentialReference credential,
            UUID draftId, String confirmationToken, String requestId, String temporaryPassword) {
        credentials.verifyCurrent(credential);
        if (confirmationToken == null || confirmationToken.length() < 32 || confirmationToken.length() > 128) {
            throw new ApiException(HttpStatus.NOT_FOUND, "AI_CONFIRMATION_UNAVAILABLE", "确认凭证不存在或已失效");
        }
        if (requestId == null || !requestId.matches("[A-Za-z0-9_-]{1,80}")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AI_WRITE_INVALID_REQUEST", "执行请求标识无效");
        }
        String tokenHash = hash(confirmationToken == null ? "" : confirmationToken);
        try {
            return executions.execute(actor, credential, draftId, tokenHash, requestId, temporaryPassword);
        } catch (org.springframework.dao.DuplicateKeyException collision) {
            throw new ApiException(HttpStatus.CONFLICT, "AI_REQUEST_CONFLICT", "该执行请求标识已用于其他变更");
        } catch (ApiException failure) {
            int status = failure.status().value();
            if (status == 400 || status == 403 || status == 404 || status == 409) invalidateAfterRejectedExecution(tokenHash);
            throw failure;
        }
    }

    @Scheduled(fixedDelayString = "${ai.assistant.write-draft-purge-ms:60000}")
    public void purgeExpiredDrafts() {
        repository.purgeExpiredDrafts(clock.instant());
    }

    private AiWriteDraft owned(CurrentUser actor, AiCredentialReference credential, UUID draftId) {
        return repository.findOwnedDraft(draftId, actor.id())
                .orElseThrow(AiWriteDraftService::unavailable);
    }

    private void invalidateAfterRejectedExecution(String tokenHash) {
        repository.lockConfirmationByTokenHash(tokenHash).ifPresent(confirmation -> {
            if ("ACTIVE".equals(confirmation.state())) {
                repository.invalidateConfirmation(confirmation.id());
                repository.setDraftState(confirmation.draftId(), "CONFIRMED", "INVALIDATED");
            }
        });
    }

    public static void requireGradeWriter(CurrentUser actor) {
        if (actor == null || !java.util.List.of("ADMIN", "TEACHER").contains(actor.role())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "AI_OPERATION_DENIED", "当前角色无权执行该操作");
        }
    }

    static void requireOperationWriter(CurrentUser actor, String operation) {
        if (AiAdministrativeWriteSupport.supports(operation)) {
            if (actor == null || !"ADMIN".equals(actor.role())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "AI_OPERATION_DENIED", "仅管理员可准备档案、账户和授权变更");
            }
            return;
        }
        requireGradeWriter(actor);
    }

    private static void ensureComplete(Map<String, Object> preview) {
        Object required = preview.get("requiresInput");
        if (required instanceof java.util.Collection<?> fields && !fields.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AI_WRITE_DETAILS_REQUIRED", "请先补充草稿所需的管理信息");
        }
    }

    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.NOT_FOUND, "AI_WRITE_DRAFT_UNAVAILABLE", "变更草稿不存在或已失效");
    }
}
