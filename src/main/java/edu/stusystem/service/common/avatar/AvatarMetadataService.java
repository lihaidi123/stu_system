package edu.stusystem.service.common.avatar;
import edu.stusystem.mapper.avatar.AvatarMetadataMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class AvatarMetadataService {
    private final AvatarMetadataMapper mapper;
    public AvatarMetadataService(AvatarMetadataMapper mapper){this.mapper=mapper;}

    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public void stage(String provider,String objectKey){
        mapper.stageCleanup(provider, objectKey, Instant.now().plusSeconds(3600));
    }

    @Transactional
    public CleanupItem replace(long ownerId,String provider,String objectKey,String contentType,int sizeBytes){
        AvatarAsset previous=find(ownerId);
        if(previous==null){
            mapper.insertAsset(ownerId, provider, objectKey, contentType, sizeBytes);
        }else{
            mapper.updateAsset(ownerId, provider, objectKey, contentType, sizeBytes);
            if(!previous.objectKey().equals(objectKey)||!previous.provider().equals(provider))enqueue(previous.provider(),previous.objectKey(),Instant.now());
        }
        mapper.deleteCleanup(provider, objectKey);
        return previous==null?null:findJob(previous.provider(),previous.objectKey());
    }

    @Transactional
    public CleanupItem remove(long ownerId){
        AvatarAsset asset=find(ownerId);if(asset==null)return null;
        mapper.deleteAsset(ownerId);
        enqueue(asset.provider(),asset.objectKey(),Instant.now());
        return findJob(asset.provider(),asset.objectKey());
    }

    public AvatarAsset find(long ownerId){
        AvatarMetadataMapper.Asset asset = mapper.findAsset(ownerId);
        return asset == null ? null : new AvatarAsset(asset.provider(), asset.objectKey(), asset.contentType(), asset.sizeBytes());
    }

    public boolean isActive(String provider,String objectKey){
        return mapper.isActive(provider, objectKey);
    }

    public List<CleanupItem> due(){
        return mapper.findDueCleanupJobs().stream()
                .map(item -> new CleanupItem(item.id(), item.provider(), item.objectKey(), item.attempts())).toList();
    }

    public void deleteJob(long id){mapper.deleteCleanupJob(id);}
    public void retryLater(CleanupItem item){
        long seconds=Math.min(3600L,30L<<Math.min(item.attempts(),7));
        mapper.rescheduleCleanupJob(item.id(), Instant.now().plusSeconds(seconds));
    }

    private void enqueue(String provider,String objectKey,Instant availableAt){
        mapper.enqueueCleanup(provider, objectKey, availableAt);
    }
    private CleanupItem findJob(String provider,String objectKey){
        AvatarMetadataMapper.CleanupJob item = mapper.findCleanupJob(provider, objectKey);
        return item == null ? null : new CleanupItem(item.id(), item.provider(), item.objectKey(), item.attempts());
    }

    public record AvatarAsset(String provider,String objectKey,String contentType,int sizeBytes){}
    public record CleanupItem(long id,String provider,String objectKey,int attempts){}
}
