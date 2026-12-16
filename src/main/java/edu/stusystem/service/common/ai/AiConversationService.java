package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.entity.ai.AiMessageStatus;
import edu.stusystem.mapper.ai.AiConversationRepository;
import edu.stusystem.service.common.identity.IdentityService;
import org.springframework.dao.DataAccessException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class AiConversationService {
    private static final int MAX_CONVERSATIONS = 50;
    private static final int MAX_MESSAGE_CHARS = 2000;
    private static final int MAX_MESSAGES = 100;
    private static final Duration IDLE_TTL = Duration.ofDays(30);
    private final IdentityService identity;
    private final AiConversationRepository repository;
    private final Clock clock;

    @Autowired
    public AiConversationService(IdentityService identity, AiConversationRepository repository) {
        this(identity, repository, Clock.systemUTC());
    }
    AiConversationService(IdentityService identity, AiConversationRepository repository, Clock clock) {
        this.identity = identity; this.repository = repository; this.clock = clock;
    }

    @Transactional
    public AiConversationRepository.Conversation create(CurrentUser user, AiCredentialReference credential) {
        checkCredential(user, credential);
        Instant now = clock.instant();
        repository.lockOwner(user.id());
        if (repository.countActive(user.id(), now) >= MAX_CONVERSATIONS) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "AI_LIMIT_EXCEEDED", "未过期会话数量已达上限");
        }
        return repository.create(UUID.randomUUID(), user.id(), user.authVersion(), credential.credentialFingerprint(), now, now.plus(IDLE_TTL));
    }

    public List<AiConversationRepository.Conversation> list(CurrentUser user, AiCredentialReference credential) {
        checkCredential(user, credential);
        return repository.findActive(user.id(), clock.instant(), MAX_CONVERSATIONS);
    }

    public AiConversationRepository.Conversation get(CurrentUser user, AiCredentialReference credential, UUID id) {
        checkCredential(user, credential);
        var conversation = owned(user, credential, id);
        if (!conversation.expiresAt().isAfter(clock.instant())) throw expired();
        return conversation;
    }

    public List<AiConversationRepository.Message> messages(CurrentUser user, AiCredentialReference credential, UUID id) {
        get(user, credential, id);
        return repository.findMessages(id);
    }

    public boolean hasGeneratedTitle(CurrentUser user, AiCredentialReference credential, UUID id) {
        String title = get(user, credential, id).title();
        return title != null && !title.isBlank() && !"新会话".equals(title);
    }

    public void verifyConversation(CurrentUser user, AiCredentialReference credential, UUID id) {
        checkCredential(user, credential);
        var conversation = owned(user, credential, id);
        if (!conversation.expiresAt().isAfter(clock.instant())) throw expired();
    }

    @Transactional
    public void updateGeneratedTitle(CurrentUser user, AiCredentialReference credential, UUID id, String title) {
        checkCredential(user, credential);
        get(user, credential, id);
        if (title == null || title.isBlank()) return;
        String normalized = title.replaceAll("[\\r\\n\\t]+", " ").replaceAll("\\s{2,}", " ").trim()
                .replaceFirst("^(?:标题|会话标题|title)\\s*[:：]\\s*", "")
                .replaceAll("^[\\\"'“”‘’#*]+|[\\\"'“”‘’#*]+$", "").trim();
        if (normalized.length() > 80) normalized = normalized.substring(0, 80).trim();
        if (!normalized.isBlank()) repository.updateTitle(id, user.id(), normalized);
    }

    @Transactional
    public void delete(CurrentUser user, AiCredentialReference credential, UUID id) {
        checkCredential(user, credential);
        repository.lockOwner(user.id());
        owned(user, credential, id);
        repository.delete(id, user.id());
    }

    @Transactional
    public AiConversationRepository.Message beginMessage(CurrentUser user, AiCredentialReference credential,
            UUID conversationId, String clientRequestId, String safeIntent) {
        checkCredential(user, credential);
        repository.lockOwner(user.id());
        var conversation = owned(user, credential, conversationId);
        Instant now = clock.instant();
        if (!conversation.expiresAt().isAfter(now)) throw expired();
        if (clientRequestId == null || !clientRequestId.matches("[A-Za-z0-9_-]{1,80}")
                || safeIntent == null || safeIntent.isBlank() || safeIntent.length() > MAX_MESSAGE_CHARS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AI_LIMIT_EXCEEDED", "请求标识或消息长度无效");
        }
        String digest = sha256(safeIntent);
        var existing = repository.findMessageByRequest(conversationId, clientRequestId);
        if (existing.isPresent()) {
            if (!digest.equals(sha256(existing.get().intentText()))) throw conflict();
            return existing.get();
        }
        if (conversation.version() >= MAX_MESSAGES) throw new ApiException(HttpStatus.CONFLICT, "AI_LIMIT_EXCEEDED", "会话消息数已达上限，请新建会话");
        return repository.insertMessage(UUID.randomUUID(), conversationId, clientRequestId, "USER",
                Math.toIntExact(conversation.version() + 1), safeIntent, digest, now, now.plus(IDLE_TTL));
    }

    @Transactional
    public boolean claimMessage(CurrentUser user, AiCredentialReference credential, UUID conversationId, UUID messageId) {
        checkCredential(user, credential);
        owned(user, credential, conversationId);
        return repository.claimMessage(conversationId, messageId, user.id());
    }

    public void finishMessage(AiCredentialReference credential, UUID conversationId, UUID messageId, AiMessageStatus status) {
        if (credential == null || status == null || !status.isTerminal()) throw new IllegalArgumentException("Terminal message status required");
        repository.transitionMessage(conversationId, messageId, credential.accountId(),
                AiMessageStatus.RUNNING, status);
    }

    @Transactional
    public void completeMessage(CurrentUser user, AiCredentialReference credential, UUID conversationId,
            UUID messageId, String safeResponse) {
        completeMessage(user, credential, conversationId, messageId, safeResponse, null);
    }

    @Transactional
    public void completeMessage(CurrentUser user, AiCredentialReference credential, UUID conversationId,
            UUID messageId, String safeResponse, String responseScopeHash) {
        checkCredential(user, credential);
        if (safeResponse == null || safeResponse.isBlank() || safeResponse.length() > 16000) {
            throw new IllegalArgumentException("Validated assistant response required");
        }
        if (responseScopeHash != null && !responseScopeHash.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Valid scope fingerprint required");
        }
        get(user, credential, conversationId);
        if (!repository.completeMessage(conversationId, messageId, user.id(), safeResponse, responseScopeHash)) {
            throw unavailable();
        }
    }

    @Scheduled(fixedDelayString = "${ai.assistant.cleanup-delay:300000}")
    @Transactional
    public void purgeExpiredConversations() {
        repository.purgeExpired(clock.instant());
    }

    private AiConversationRepository.Conversation owned(CurrentUser user, AiCredentialReference credential, UUID id) {
        var value = repository.findOwned(id, user.id());
        if (value.isEmpty()) throw unavailable();
        // Conversation history belongs to the account. Every operation still verifies that the
        // caller holds a currently valid credential, including authVersion and jti revocation.
        return value.get();
    }
    private void checkCredential(CurrentUser user, AiCredentialReference credential) {
        if (user == null || credential == null || credential.accountId() != user.id()
                || credential.authVersion() != user.authVersion() || !credential.role().equals(user.role())) throw unauthorized();
        try {
            if (!credential.isCurrent(identity, clock.instant())) throw unauthorized();
        } catch (DataAccessException failure) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_STATE_UNAVAILABLE", "认证状态暂不可用");
        }
    }
    private static ApiException unavailable() { return new ApiException(HttpStatus.NOT_FOUND, "AI_CONVERSATION_UNAVAILABLE", "会话不存在或不可访问"); }
    private static ApiException expired() { return new ApiException(HttpStatus.GONE, "AI_CONVERSATION_EXPIRED", "会话已过期"); }
    private static ApiException unauthorized() { return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "登录信息无效或账户暂不可用"); }
    private static ApiException conflict() { return new ApiException(HttpStatus.CONFLICT, "AI_REQUEST_CONFLICT", "请求标识已用于其他消息"); }
    private static String sha256(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}
