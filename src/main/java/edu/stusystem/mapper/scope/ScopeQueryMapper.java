package edu.stusystem.mapper.scope;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.entity.scope.ScopeResource;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** All target lookups include the caller's scope; there is no unscoped existence fallback. */
public interface ScopeQueryMapper {
    boolean visibleTarget(CurrentUser user, ScopeResource resource, long id);
    long countOptions(CurrentUser user, ScopeResource resource, String keyword);
    List<Map<String, Object>> findOptions(CurrentUser user, ScopeResource resource, String keyword, int limit, long offset);
    Optional<Map<String, Object>> findOptionById(CurrentUser user, ScopeResource resource, long id);
    List<String> scopeKeys(CurrentUser user);
}
