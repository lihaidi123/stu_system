package edu.stusystem.mapper.ai;

import edu.stusystem.dto.ai.AiChartIntent;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class MyBatisAiChartBlockRepository implements AiChartBlockRepository {
    private final AiChartBlockPlusMapper m;

    public MyBatisAiChartBlockRepository(AiChartBlockPlusMapper m) { this.m = m; }

    private Block b(Map<String, Object> x) {
        Object studentId = x.get("student_id");
        return new Block(UUID.fromString((String) x.get("id")),
                UUID.fromString((String) x.get("conversation_id")),
                UUID.fromString((String) x.get("message_id")),
                ((Number) x.get("block_order")).intValue(),
                AiChartIntent.ChartType.valueOf((String) x.get("chart_type")),
                AiChartIntent.ChartMetric.valueOf((String) x.get("metric")),
                AiChartIntent.ChartGroup.valueOf((String) x.get("group_by")),
                studentId instanceof Number number ? number.longValue() : null);
    }

    public boolean insert(UUID a, UUID b, UUID c, int d, AiChartIntent.ChartType e, AiChartIntent.ChartMetric f,
            AiChartIntent.ChartGroup g, Long studentId) {
        return m.insert(a.toString(), b.toString(), c.toString(), d, e.name(), f.name(), g.name(), studentId) == 1;
    }

    public List<Block> findForMessages(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) return List.of();
        return m.findForMessages(ids.stream().map(UUID::toString).toList()).stream().map(this::b).toList();
    }

    public Optional<Block> findOwned(UUID a, UUID b, long c) {
        Map<String, Object> x = m.findOwned(a.toString(), b.toString(), c);
        return x == null ? Optional.empty() : Optional.of(this.b(x));
    }
}
