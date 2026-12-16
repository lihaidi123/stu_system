package edu.stusystem.dto.ai;

public record AiPermissionExplanation(
        String role, String scopeRule,
        boolean directoryScopeAvailable, boolean gradeScopeAvailable, boolean classRankingAllowed,
        boolean writeOperationsEnabled, boolean adminWriteOperationsEnabled, boolean passwordExpandsPermissions,
        String scopeNotice, String unavailableTargetMessage) {}
