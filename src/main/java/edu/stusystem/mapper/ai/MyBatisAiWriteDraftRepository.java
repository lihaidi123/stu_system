package edu.stusystem.mapper.ai;

import edu.stusystem.entity.ai.AiConfirmation;
import edu.stusystem.entity.ai.AiWriteDraft;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class MyBatisAiWriteDraftRepository implements AiWriteDraftRepository {
    private final AiWriteDraftPlusMapper m;

    public MyBatisAiWriteDraftRepository(AiWriteDraftPlusMapper m) { this.m = m; }

    public void insertDraft(AiWriteDraft d) { m.insertDraft(d); }

    public Optional<AiWriteDraft> findOwnedDraft(UUID id, long o) {
        return Optional.ofNullable(m.findOwnedDraft(id.toString(), o));
    }

    public Optional<AiWriteDraft> lockOwnedDraft(UUID id, long o) {
        return Optional.ofNullable(m.lockOwnedDraft(id.toString(), o));
    }

    public List<AiWriteDraft> findActiveDrafts(UUID c, long o, Instant n) {
        return m.findActiveDrafts(c.toString(), o, n);
    }

    public int setDraftState(UUID i, String f, String t) {
        return m.setDraftState(i.toString(), f, t);
    }

    public boolean cancelDraft(UUID i, long o) {
        return m.cancelDraft(i.toString(), o) == 1;
    }

    public int updatePreparedDraft(UUID i, String c, String p, String d) {
        return m.updatePreparedDraft(i.toString(), c, p, d);
    }

    public void invalidateActiveConfirmations(UUID d) { m.invalidateActiveConfirmations(d.toString()); }
    public void insertConfirmation(AiConfirmation c) { m.insertConfirmation(c); }

    public Optional<AiConfirmation> lockConfirmationByTokenHash(String h) {
        return Optional.ofNullable(m.lockConfirmationByTokenHash(h));
    }

    public Optional<AiConfirmation> findConsumedByRequestId(long o, String r) {
        return Optional.ofNullable(m.findConsumedByRequestId(o, r));
    }

    public int consumeConfirmation(UUID i, String r, String j) {
        return m.consumeConfirmation(i.toString(), r, j);
    }

    public int invalidateConfirmation(UUID i) { return m.invalidateConfirmation(i.toString()); }
    public int purgeExpiredDrafts(Instant n) { return m.purgeExpiredDrafts(n); }
}
