package edu.stusystem.mapper.avatar;

import java.time.Instant;
import java.util.List;

public interface AvatarMetadataMapper {
    void stageCleanup(String provider, String objectKey, Instant availableAt);
    Asset findAsset(long ownerId);
    void insertAsset(long ownerId, String provider, String objectKey, String contentType, int sizeBytes);
    void updateAsset(long ownerId, String provider, String objectKey, String contentType, int sizeBytes);
    void deleteAsset(long ownerId);
    boolean isActive(String provider, String objectKey);
    void deleteCleanup(String provider, String objectKey);
    void enqueueCleanup(String provider, String objectKey, Instant availableAt);
    CleanupJob findCleanupJob(String provider, String objectKey);
    List<CleanupJob> findDueCleanupJobs();
    void deleteCleanupJob(long id);
    void rescheduleCleanupJob(long id, Instant availableAt);

    record Asset(String provider, String objectKey, String contentType, int sizeBytes) { }
    record CleanupJob(long id, String provider, String objectKey, int attempts) { }
}
