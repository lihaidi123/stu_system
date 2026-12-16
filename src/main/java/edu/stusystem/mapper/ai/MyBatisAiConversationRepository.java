package edu.stusystem.mapper.ai;

import edu.stusystem.entity.ai.AiMessageStatus;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class MyBatisAiConversationRepository implements AiConversationRepository {
    private final AiConversationPlusMapper m;

    public MyBatisAiConversationRepository(AiConversationPlusMapper m) {
        this.m = m;
    }

    public void lockOwner(long x) { m.lockOwner(x); }
    public long countActive(long x, Instant n) { return m.countActive(x, n); }

    public Conversation create(UUID id, long a, long v, String f, Instant n, Instant e) {
        m.create(id.toString(), a, v, f, n, e);
        return new Conversation(id, a, v, f, n, n, e, 0);
    }

    public List<Conversation> findActive(long a, Instant n, int l) { return m.findActive(a, n, l); }

    public Optional<Conversation> findOwned(UUID id, long a) {
        return Optional.ofNullable(m.findOwned(id.toString(), a));
    }

    public boolean updateTitle(UUID id, long a, String t) { return m.updateTitle(id.toString(), a, t) == 1; }
    public void delete(UUID id, long a) { m.delete(id.toString(), a); }
    public int purgeExpired(Instant n) { return m.purgeExpired(n); }

    public Optional<Message> findMessageByRequest(UUID id, String r) {
        return Optional.ofNullable(m.findMessageByRequest(id.toString(), r));
    }

    public List<Message> findMessages(UUID id) { return m.findMessages(id.toString()); }

    public Message insertMessage(UUID id, UUID c, String r, String role, int s, String i, String d, Instant n, Instant e) {
        m.insertMessage(id.toString(), c.toString(), r, role, s, i, d);
        m.touch(c.toString(), n, e);
        return new Message(id, c, r, role, "QUEUED", s, i);
    }

    public boolean claimMessage(UUID c, UUID id, long a) {
        return m.claimMessage(c.toString(), id.toString(), a) == 1;
    }

    public boolean transitionMessage(UUID c, UUID id, long a, AiMessageStatus x, AiMessageStatus y) {
        return m.transitionMessage(c.toString(), id.toString(), a, x.name(), y.name()) == 1;
    }

    public boolean completeMessage(UUID c, UUID id, long a, String response, String scopeHash) {
        return m.completeMessage(c.toString(), id.toString(), a, response, scopeHash) == 1;
    }
}
