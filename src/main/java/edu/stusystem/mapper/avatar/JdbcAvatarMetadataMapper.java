package edu.stusystem.mapper.avatar;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

@Repository
public class JdbcAvatarMetadataMapper implements AvatarMetadataMapper {
    private final JdbcTemplate jdbc;

    public JdbcAvatarMetadataMapper(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override public void stageCleanup(String provider, String objectKey, Instant availableAt) {
        jdbc.update("INSERT INTO avatar_cleanup_job(storage_provider,object_key,available_at) VALUES(?,?,?) ON DUPLICATE KEY UPDATE available_at=VALUES(available_at)",
                provider, objectKey, Timestamp.from(availableAt));
    }

    @Override public Asset findAsset(long ownerId) {
        List<Asset> rows = jdbc.query("SELECT storage_provider,object_key,content_type,size_bytes FROM avatar_asset WHERE owner_account_id=?",
                (rs, rowNum) -> new Asset(rs.getString(1), rs.getString(2), rs.getString(3), rs.getInt(4)), ownerId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    @Override public void insertAsset(long ownerId, String provider, String objectKey, String contentType, int sizeBytes) {
        jdbc.update("INSERT INTO avatar_asset(owner_account_id,storage_provider,object_key,content_type,size_bytes) VALUES(?,?,?,?,?)",
                ownerId, provider, objectKey, contentType, sizeBytes);
    }

    @Override public void updateAsset(long ownerId, String provider, String objectKey, String contentType, int sizeBytes) {
        jdbc.update("UPDATE avatar_asset SET storage_provider=?,object_key=?,content_type=?,size_bytes=? WHERE owner_account_id=?",
                provider, objectKey, contentType, sizeBytes, ownerId);
    }

    @Override public void deleteAsset(long ownerId) {
        jdbc.update("DELETE FROM avatar_asset WHERE owner_account_id=?", ownerId);
    }

    @Override public boolean isActive(String provider, String objectKey) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM avatar_asset WHERE storage_provider=? AND object_key=?",
                Integer.class, provider, objectKey);
        return count != null && count > 0;
    }

    @Override public void deleteCleanup(String provider, String objectKey) {
        jdbc.update("DELETE FROM avatar_cleanup_job WHERE storage_provider=? AND object_key=?", provider, objectKey);
    }

    @Override public void enqueueCleanup(String provider, String objectKey, Instant availableAt) {
        jdbc.update("INSERT INTO avatar_cleanup_job(storage_provider,object_key,available_at) VALUES(?,?,?) ON DUPLICATE KEY UPDATE available_at=LEAST(available_at,VALUES(available_at))",
                provider, objectKey, Timestamp.from(availableAt));
    }

    @Override public CleanupJob findCleanupJob(String provider, String objectKey) {
        List<CleanupJob> rows = jdbc.query("SELECT id,storage_provider,object_key,attempt_count FROM avatar_cleanup_job WHERE storage_provider=? AND object_key=?",
                (rs, rowNum) -> new CleanupJob(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getInt(4)), provider, objectKey);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    @Override public List<CleanupJob> findDueCleanupJobs() {
        return jdbc.query("SELECT id,storage_provider,object_key,attempt_count FROM avatar_cleanup_job WHERE available_at<=CURRENT_TIMESTAMP(6) ORDER BY id LIMIT 100",
                (rs, rowNum) -> new CleanupJob(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getInt(4)));
    }

    @Override public void deleteCleanupJob(long id) {
        jdbc.update("DELETE FROM avatar_cleanup_job WHERE id=?", id);
    }

    @Override public void rescheduleCleanupJob(long id, Instant availableAt) {
        jdbc.update("UPDATE avatar_cleanup_job SET attempt_count=attempt_count+1,available_at=?,last_error_code='STORAGE_UNAVAILABLE' WHERE id=?",
                Timestamp.from(availableAt), id);
    }
}
