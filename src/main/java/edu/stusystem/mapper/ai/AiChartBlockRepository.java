package edu.stusystem.mapper.ai;

import edu.stusystem.dto.ai.AiChartIntent;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AiChartBlockRepository {
    boolean insert(UUID blockId, UUID conversationId, UUID messageId, int order, AiChartIntent.ChartType type,
            AiChartIntent.ChartMetric metric, AiChartIntent.ChartGroup groupBy, Long studentId);
    default boolean insert(UUID blockId, UUID conversationId, UUID messageId, int order, AiChartIntent.ChartType type,
            AiChartIntent.ChartMetric metric, AiChartIntent.ChartGroup groupBy) {
        return insert(blockId, conversationId, messageId, order, type, metric, groupBy, null);
    }
    List<Block> findForMessages(List<UUID> messageIds);
    Optional<Block> findOwned(UUID conversationId, UUID blockId, long accountId);

    record Block(UUID id, UUID conversationId, UUID messageId, int order, AiChartIntent.ChartType type,
            AiChartIntent.ChartMetric metric, AiChartIntent.ChartGroup groupBy, Long studentId) {
        public Block(UUID id, UUID conversationId, UUID messageId, int order, AiChartIntent.ChartType type,
                AiChartIntent.ChartMetric metric, AiChartIntent.ChartGroup groupBy) {
            this(id, conversationId, messageId, order, type, metric, groupBy, null);
        }
    }
}
