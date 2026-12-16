package edu.stusystem.service.common.ai;

import edu.stusystem.common.CurrentUser;
import edu.stusystem.dto.ai.AiPermissionExplanation;
import edu.stusystem.service.common.scope.QueryScopeGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiPermissionExplanationService {
    private final QueryScopeGuard guard;

    public AiPermissionExplanationService(QueryScopeGuard guard) { this.guard = guard; }

    @Transactional(isolation = Isolation.READ_COMMITTED, readOnly = true)
    public AiPermissionExplanation explain(CurrentUser actor) {
        var snapshot = guard.open(actor);
        var user = snapshot.user();
        boolean hasClass = snapshot.keys().stream().anyMatch(key -> key.startsWith("CLASS:"));
        boolean hasCourse = snapshot.keys().stream().anyMatch(key -> key.startsWith("COURSE:"));
        boolean hasSelf = user.studentId() != null && snapshot.keys().stream().anyMatch(key -> key.startsWith("SELF_CLASS:"));
        boolean directory = switch (user.role()) {
            case "ADMIN" -> true;
            case "TEACHER", "COUNSELOR" -> hasClass;
            default -> hasSelf;
        };
        boolean grades = "TEACHER".equals(user.role()) ? hasClass && hasCourse : directory;
        boolean gradeWrites = grades && java.util.List.of("ADMIN", "TEACHER").contains(user.role());
        String rule = switch (user.role()) {
            case "ADMIN" -> "可查询当前管理员可读的业务范围；可通过 AI 草稿新增、修改和删除学生档案，新增、修改和逻辑删除教师/辅导员账户，以及整体替换其班级/课程授权；另可准备单条成绩新增、修改和删除。每项都须在应用内补充缺失标识、核对完整预览并输入当前密码确认；新账户临时密码单独输入。角色、密码重置、学生账户绑定、批量和导入不提供 AI 操作。";
            case "TEACHER" -> "学生目录限授权班级；成绩与统计限授权班级和授权课程的交集，不提供全科排名。可在该交集内通过单条成绩变更草稿新增、修改或删除成绩，须核对预览并输入当前密码确认。";
            case "COUNSELOR" -> "仅可查询当前负责班级的信息、成绩与统计；不提供成绩写入或导出。";
            default -> "仅可查询本人档案、成绩、统计和本人排名。";
        };
        String notice = !directory ? "当前账户暂无可查询范围，可联系管理员核查授权。"
                : !grades ? "当前账户暂无成绩查询范围；学生目录仍限授权班级。" : "查询结果始终由服务端按当前权限过滤。";
        var result = new AiPermissionExplanation(user.role(), rule, directory, grades,
                directory && !"TEACHER".equals(user.role()), gradeWrites, "ADMIN".equals(user.role()), false, notice,
                QueryScopeGuard.TARGET_UNAVAILABLE_MESSAGE);
        guard.finish(snapshot);
        return result;
    }
}
