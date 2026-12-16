package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.entity.ai.AiConfirmation;
import edu.stusystem.entity.ai.AiWriteDraft;
import edu.stusystem.mapper.ai.AiWriteDraftRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

@Service
public class AiWriteExecutionTransaction {
    private final AiWriteDraftRepository drafts;
    private final AiConversationService conversations;
    private final AiCredentialBoundedExecutor credentials;
    private final AiWriteDraftSupport support;
    private final Clock clock;

    @Autowired
    public AiWriteExecutionTransaction(AiWriteDraftRepository drafts, AiConversationService conversations,
            AiCredentialBoundedExecutor credentials, AiWriteDraftSupport support) {
        this(drafts, conversations, credentials, support, Clock.systemUTC());
    }

    AiWriteExecutionTransaction(AiWriteDraftRepository drafts, AiConversationService conversations,
            AiCredentialBoundedExecutor credentials, AiWriteDraftSupport support, Clock clock) {
        this.drafts = drafts;
        this.conversations = conversations;
        this.credentials = credentials;
        this.support = support;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> execute(CurrentUser actor, AiCredentialReference credential,
            UUID draftId, String tokenHash, String requestId) {
        return execute(actor, credential, draftId, tokenHash, requestId, null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> execute(CurrentUser actor, AiCredentialReference credential,
            UUID draftId, String tokenHash, String requestId, String temporaryPassword) {
        AiWriteDraftService.requireGradeWriter(actor);
        credentials.verifyCurrent(credential);
        var previousRequest = drafts.findConsumedByRequestId(actor.id(), requestId);
        if (previousRequest.isPresent()) {
            AiConfirmation previous = previousRequest.get();
            if (previous.draftId().equals(draftId) && previous.tokenHash().equals(tokenHash)) {
                return support.result(previous.resultJson());
            }
            throw requestConflict();
        }
        var confirmation = drafts.lockConfirmationByTokenHash(tokenHash)
                .orElseThrow(AiWriteExecutionTransaction::unavailable);
        if (confirmation.ownerAccountId() != actor.id()
                || confirmation.authVersion() != actor.authVersion()
                || !confirmation.credentialFingerprint().equals(credential.credentialFingerprint())
                || !confirmation.draftId().equals(draftId)) throw unavailable();
        if ("CONSUMED".equals(confirmation.state())) {
            if (requestId.equals(confirmation.executionRequestId())) return support.result(confirmation.resultJson());
            throw consumed();
        }
        if (!"ACTIVE".equals(confirmation.state()) || !confirmation.expiresAt().isAfter(clock.instant())) {
            throw consumed();
        }
        AiWriteDraft draft = drafts.lockOwnedDraft(draftId, actor.id())
                .orElseThrow(AiWriteExecutionTransaction::unavailable);
        AiWriteDraftService.requireOperationWriter(actor, draft.operation());
        if ("ACCOUNT_CREATE".equals(draft.operation())) {
            if (temporaryPassword == null || temporaryPassword.isBlank()) throw invalidDetails();
        } else if (temporaryPassword != null) {
            throw invalidDetails();
        }
        if (!"CONFIRMED".equals(draft.state()) || !draft.expiresAt().isAfter(clock.instant())
                || draft.authVersion() != actor.authVersion() || !draft.digest().equals(confirmation.digest())) {
            throw stale();
        }
        conversations.verifyConversation(actor, credential, draft.conversationId());
        if (AiAdministrativeWriteSupport.supports(draft.operation())) {
            support.lockExecutionTarget(actor, draft);
        }
        ensureComplete(support.revalidate(actor, draft));
        credentials.verifyCurrent(credential);
        Map<String, Object> result = support.execute(actor, draft, temporaryPassword);
        credentials.verifyCurrent(credential);
        String resultJson = support.serializeResult(result);
        Map<String, Object> stableResult = support.result(resultJson);
        if (drafts.consumeConfirmation(confirmation.id(), requestId, resultJson) != 1
                || drafts.setDraftState(draft.id(), "CONFIRMED", "EXECUTED") != 1) {
            throw stale();
        }
        return stableResult;
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.NOT_FOUND, "AI_WRITE_DRAFT_UNAVAILABLE", "变更草稿不存在或已失效");
    }
    private static ApiException consumed() {
        return new ApiException(HttpStatus.CONFLICT, "AI_CONFIRMATION_CONSUMED", "确认凭证已使用或失效，请重新准备变更");
    }
    private static ApiException requestConflict() {
        return new ApiException(HttpStatus.CONFLICT, "AI_REQUEST_CONFLICT", "该执行请求标识已用于其他变更");
    }
    private static ApiException stale() {
        return new ApiException(HttpStatus.CONFLICT, "AI_WRITE_DRAFT_STALE", "变更对象或版本已变化，请重新准备草稿");
    }
    private static ApiException invalidDetails() {
        return new ApiException(HttpStatus.BAD_REQUEST, "AI_WRITE_INVALID_CONFIRMATION", "该变更的执行字段无效");
    }
    private static void ensureComplete(Map<String, Object> preview) {
        Object required = preview.get("requiresInput");
        if (required instanceof java.util.Collection<?> fields && !fields.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AI_WRITE_DETAILS_REQUIRED", "请先补充草稿所需的管理信息");
        }
    }
}
