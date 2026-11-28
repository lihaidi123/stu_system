package edu.stusystem.service.common.identity;
import edu.stusystem.common.ApiException;
import edu.stusystem.mapper.identity.IdentityRepository;
import edu.stusystem.mapper.identity.JdbcIdentityRepository;
import edu.stusystem.common.CurrentUser;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;

@Service
public class SensitivePasswordVerificationService {
    private static final long FAILURE_LIMIT=3;
    private static final Duration FAILURE_WINDOW=Duration.ofMinutes(5);
    private static final Duration LOCK_DURATION=Duration.ofMinutes(5);
    private final IdentityRepository identities;
    private final PasswordEncoder passwords;
    private final AtomicRateLimitService rateLimits;

    public SensitivePasswordVerificationService(JdbcTemplate db,PasswordEncoder passwords,AtomicRateLimitService rateLimits){this(new JdbcIdentityRepository(db),passwords,rateLimits);}
    @Autowired public SensitivePasswordVerificationService(IdentityRepository identities,PasswordEncoder passwords,AtomicRateLimitService rateLimits){this.identities=identities;this.passwords=passwords;this.rateLimits=rateLimits;}

    public Map<String,Object> verify(CurrentUser actor,String currentPassword){
        if(actor==null)throw new ApiException(HttpStatus.UNAUTHORIZED,"UNAUTHORIZED","请重新登录");
        String prefix="auth:sensitive:account:"+actor.id();
        String failureKey=prefix+":failures",lockKey=prefix+":locked";
        if(rateLimits.isLimited(lockKey))throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,"SENSITIVE_VERIFICATION_LOCKED","密码验证次数过多，请5分钟后重试");
        String hash;
        try{hash=identities.findActivePasswordHash(actor.id());}
        catch(EmptyResultDataAccessException missing){throw new ApiException(HttpStatus.UNAUTHORIZED,"UNAUTHORIZED","账户当前不可用");}
        catch(DataAccessException unavailable){throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,"AUTH_STATE_UNAVAILABLE","账户验证暂不可用");}
        if(currentPassword==null||!passwords.matches(currentPassword,hash)){
            rateLimits.recordFailure(failureKey,lockKey,FAILURE_LIMIT,FAILURE_WINDOW,LOCK_DURATION);
            throw new ApiException(HttpStatus.UNAUTHORIZED,"CURRENT_PASSWORD_INVALID","当前密码验证失败");
        }
        rateLimits.clear(failureKey,lockKey);
        return Map.of("verified",true);
    }
}
