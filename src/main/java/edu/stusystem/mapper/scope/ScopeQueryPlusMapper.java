package edu.stusystem.mapper.scope;
import org.apache.ibatis.annotations.Mapper; import org.apache.ibatis.annotations.Param; import java.util.*;
@Mapper public interface ScopeQueryPlusMapper {
 boolean visible(@Param("u") edu.stusystem.common.CurrentUser user,@Param("r") String resource,@Param("targetId") long id);
 long count(@Param("u") edu.stusystem.common.CurrentUser user,@Param("r") String resource,@Param("keyword") String keyword);
 List<Map<String,Object>> options(@Param("u") edu.stusystem.common.CurrentUser user,@Param("r") String resource,@Param("keyword") String keyword,@Param("limit") int limit,@Param("offset") long offset);
 Map<String,Object> option(@Param("u") edu.stusystem.common.CurrentUser user,@Param("r") String resource,@Param("targetId") long id);
 List<String> scopeKeys(@Param("u") edu.stusystem.common.CurrentUser user);
}
