package edu.stusystem.mapper.avatar;

import org.apache.ibatis.annotations.*;
import java.time.Instant;
import java.util.List;

@Mapper
public interface AvatarPlusMapper {
    @Insert("INSERT INTO avatar_cleanup_job(storage_provider,object_key,available_at) VALUES(#{provider},#{objectKey},#{availableAt}) ON DUPLICATE KEY UPDATE available_at=VALUES(available_at)")
    void stageCleanup(@Param("provider") String provider,@Param("objectKey") String objectKey,@Param("availableAt") Instant availableAt);
    @Select("SELECT storage_provider provider,object_key,content_type contentType,size_bytes sizeBytes FROM avatar_asset WHERE owner_account_id=#{ownerId}")
    AvatarMetadataMapper.Asset findAsset(long ownerId);
    @Insert("INSERT INTO avatar_asset(owner_account_id,storage_provider,object_key,content_type,size_bytes) VALUES(#{ownerId},#{provider},#{objectKey},#{contentType},#{sizeBytes})")
    void insertAsset(long ownerId,String provider,String objectKey,String contentType,int sizeBytes);
    @Update("UPDATE avatar_asset SET storage_provider=#{provider},object_key=#{objectKey},content_type=#{contentType},size_bytes=#{sizeBytes} WHERE owner_account_id=#{ownerId}")
    void updateAsset(long ownerId,String provider,String objectKey,String contentType,int sizeBytes);
    @Delete("DELETE FROM avatar_asset WHERE owner_account_id=#{ownerId}") void deleteAsset(long ownerId);
    @Select("SELECT COUNT(*)>0 FROM avatar_asset WHERE storage_provider=#{provider} AND object_key=#{objectKey}") boolean isActive(String provider,String objectKey);
    @Delete("DELETE FROM avatar_cleanup_job WHERE storage_provider=#{provider} AND object_key=#{objectKey}") void deleteCleanup(String provider,String objectKey);
    @Insert("INSERT INTO avatar_cleanup_job(storage_provider,object_key,available_at) VALUES(#{provider},#{objectKey},#{availableAt}) ON DUPLICATE KEY UPDATE available_at=LEAST(available_at,VALUES(available_at))") void enqueueCleanup(String provider,String objectKey,Instant availableAt);
    @Select("SELECT id,storage_provider provider,object_key,attempt_count attempts FROM avatar_cleanup_job WHERE storage_provider=#{provider} AND object_key=#{objectKey}") AvatarMetadataMapper.CleanupJob findCleanupJob(String provider,String objectKey);
    @Select("SELECT id,storage_provider provider,object_key,attempt_count attempts FROM avatar_cleanup_job WHERE available_at<=CURRENT_TIMESTAMP(6) ORDER BY id LIMIT 100") List<AvatarMetadataMapper.CleanupJob> findDueCleanupJobs();
    @Delete("DELETE FROM avatar_cleanup_job WHERE id=#{id}") void deleteCleanupJob(long id);
    @Update("UPDATE avatar_cleanup_job SET attempt_count=attempt_count+1,available_at=#{availableAt},last_error_code='STORAGE_UNAVAILABLE' WHERE id=#{id}") void rescheduleCleanupJob(long id,Instant availableAt);
}
