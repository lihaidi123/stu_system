package edu.stusystem.mapper.avatar;
import org.springframework.stereotype.Repository;
import java.time.Instant; import java.util.List;
@Repository
public class MyBatisAvatarMetadataMapper implements AvatarMetadataMapper {
 private final AvatarPlusMapper mapper; public MyBatisAvatarMetadataMapper(AvatarPlusMapper mapper){this.mapper=mapper;}
 public void stageCleanup(String p,String k,Instant a){mapper.stageCleanup(p,k,a);} public Asset findAsset(long o){return mapper.findAsset(o);}
 public void insertAsset(long o,String p,String k,String c,int s){mapper.insertAsset(o,p,k,c,s);} public void updateAsset(long o,String p,String k,String c,int s){mapper.updateAsset(o,p,k,c,s);}
 public void deleteAsset(long o){mapper.deleteAsset(o);} public boolean isActive(String p,String k){return mapper.isActive(p,k);} public void deleteCleanup(String p,String k){mapper.deleteCleanup(p,k);}
 public void enqueueCleanup(String p,String k,Instant a){mapper.enqueueCleanup(p,k,a);} public CleanupJob findCleanupJob(String p,String k){return mapper.findCleanupJob(p,k);}
 public List<CleanupJob> findDueCleanupJobs(){return mapper.findDueCleanupJobs();} public void deleteCleanupJob(long id){mapper.deleteCleanupJob(id);} public void rescheduleCleanupJob(long id,Instant a){mapper.rescheduleCleanupJob(id,a);}
}
