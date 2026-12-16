package edu.stusystem.dto.ai;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AiSummaryExplanationRequest(@NotNull UUID snapshotId) {}
