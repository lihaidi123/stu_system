package edu.stusystem.dto.ai;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AiSummarySnapshot(
        UUID snapshotId,
        Long termId,
        Long classId,
        Long courseId,
        String scopeLabel,
        Instant generatedAt,
        Instant expiresAt,
        String datasetDigest,
        Map<String, Object> metrics) {}
