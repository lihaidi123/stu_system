package edu.stusystem.service.common.scope;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.scope.ScopeResource;
import edu.stusystem.mapper.scope.ScopeQueryMapper;
import edu.stusystem.service.common.identity.IdentityService;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

@Service
public class QueryScopeGuard {
    public static final String TARGET_UNAVAILABLE_MESSAGE = "该对象不存在或不在你的可访问范围";
    private final IdentityService identity;
    private final ScopeQueryMapper scope;

    public QueryScopeGuard(IdentityService identity, ScopeQueryMapper scope) {
        this.identity = identity;
        this.scope = scope;
    }

    public Snapshot open(CurrentUser actor) {
        var current = refresh(actor);
        return new Snapshot(current, List.copyOf(readScope(() -> scope.scopeKeys(current))));
    }

    public void finish(Snapshot snapshot) {
        var current = refresh(snapshot.user());
        if (!snapshot.keys().equals(readScope(() -> scope.scopeKeys(current)))) {
            throw new ApiException(HttpStatus.CONFLICT, "AI_SCOPE_CHANGED", "权限范围已变化，请重新查询");
        }
    }

    public void requireVisible(CurrentUser user, ScopeResource resource, Long id) {
        if (id == null) return;
        if (id <= 0 || !readScope(() -> scope.visibleTarget(user, resource, id))) throw unavailable();
    }

    public void requireTargets(CurrentUser user, Long student, Long term, Long classId, Long course) {
        requireVisible(user, ScopeResource.STUDENT, student);
        requireVisible(user, ScopeResource.TERM, term);
        requireVisible(user, ScopeResource.CLASS, classId);
        requireVisible(user, ScopeResource.COURSE, course);
    }

    private CurrentUser refresh(CurrentUser actor) {
        if (actor == null) throw unauthorized();
        CurrentUser current;
        try { current = identity.currentUser(actor.id()); }
        catch (DataAccessException unavailable) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_STATE_UNAVAILABLE", "认证状态暂不可用");
        }
        if (current.authVersion() != actor.authVersion() || !current.role().equals(actor.role())
                || !Objects.equals(current.studentId(), actor.studentId())) throw unauthorized();
        if (!List.of("ADMIN", "TEACHER", "COUNSELOR", "STUDENT").contains(current.role())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "AI_OPERATION_DENIED", "当前角色无权执行该操作");
        }
        return current;
    }

    private static <T> T readScope(Supplier<T> action) {
        try { return action.get(); }
        catch (DataAccessException failure) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_SCOPE_UNAVAILABLE", "权限状态暂不可用");
        }
    }

    public static ApiException unavailable() {
        return new ApiException(HttpStatus.NOT_FOUND, "AI_TARGET_UNAVAILABLE", TARGET_UNAVAILABLE_MESSAGE);
    }
    private static ApiException unauthorized() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "请重新登录");
    }
    public record Snapshot(CurrentUser user, List<String> keys) {}
}
