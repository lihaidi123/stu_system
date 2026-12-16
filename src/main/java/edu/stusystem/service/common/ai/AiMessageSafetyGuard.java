package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class AiMessageSafetyGuard {
    private static final int MAX_INPUT_CHARS = 2000;
    private static final int MAX_OUTPUT_CHARS = 16000;
    private static final Pattern PERSONAL_DATA = Pattern.compile(
            "(?i)(?:[\\w.+-]+@[\\w.-]+\\.[A-Z]{2,}|(?<!\\d)1[3-9]\\d{9}(?!\\d)|"
                    + "(?<!\\d)\\d{6,}(?!\\d)|\\bbearer\\s+\\S+|\\beyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_.-]+|"
                    + "(?:password|密码)\\s*[:=]\\s*\\S+|\\bsk-[A-Za-z0-9_-]{8,}|api[_-]?key\\s*[:=]\\s*\\S+)");
    private static final Pattern INDIVIDUAL_FACT_CLAIM = Pattern.compile(
            "(?i)(?:your\\s+(?:gpa|grade|score|rank)\\s+(?:is|=)\\s*\\d|"
                    + "(?:你的|该生|学生|同学).{0,8}(?:成绩|分数|绩点|排名|名次)(?:是|为|第)\\s*\\d)");
    private static final Pattern AGGREGATE_FACT_CLAIM = Pattern.compile("班级平均分.{0,8}\\d");
    private static final Pattern PROTECTED_DATA = Pattern.compile("(?:成绩|分数|绩点|排名|学号|名单|平均分|班级|课程|学生|及格率|通过率|分布|表现|趋势)");
    private static final Pattern FACT_ACTION = Pattern.compile("(?:查|查看|查询|统计|列出|告诉我|我的|该生|这个学生|多少|几名|有哪些|谁是|是多少|如何|怎么样|怎样|情况|概况|汇总|数据(?!结构)|趋势|分布|平均|通过率|及格率|表现|帮我分析|给我|发我|提供|看看|看一下)");
    private static final Pattern INDIVIDUAL_LOOKUP = Pattern.compile(
            "(?:最高分|最低分|分数最高|成绩最高|成绩最好|谁(?:的)?(?:成绩|分数|绩点)|"
                    + "(?:成绩|分数|绩点).{0,8}(?:是谁|哪位|哪个同学|哪个学生)|"
                    + "(?:姓名|名字|具体学生|个人成绩|个人分数|个人排名|第几名|名次).{0,12}(?:查|查询|告诉|显示|列出|是谁|多少)?|"
                    + "(?:查|查询|告诉我|列出|显示).{0,16}(?:某个学生|某位学生|学生姓名|同学姓名|他的成绩|她的成绩))");
    private static final Pattern STUDENT_GRADE_LOOKUP = Pattern.compile(
            "(?:同学|学生)(?:的)?(?:个人)?(?:成绩|分数|绩点|排名|名次|表现)|"
                    + "(?i)\\b(?:student|classmate)\\b.{0,20}\\b(?:grades?|scores?|gpa|rank|marks?)\\b");
    private static final Pattern AGGREGATE_REQUEST = Pattern.compile(
            "(?:平均|统计|汇总|分布|趋势|概况|整体|全体|所有|全部|及格率|通过率|人数|记录数|多少条)");
    private static final Pattern DELETE_ACTION = Pattern.compile("(?:删除|删掉|移除|去掉)");
    private static final Pattern DELETE_UNRELATED = Pattern.compile(
            "(?:成绩|分数|绩点|排名|名次|课程|选课|学期|考试|账户|账号|用户名|密码|权限|授权|班级|院系|学院|课表)");
    private static final Pattern STUDENT_DELETE_HINT = Pattern.compile("(?:学生|同学|学籍|档案|\\bstudent\\b)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern GRADE_UPDATE_SCORE = Pattern.compile(
            "(?:成绩|分数).{0,20}?(?:改为|改成|改到|修改为|修改成|调整为|调整成|设为|变成)\\s*([0-9]+(?:\\.[0-9]+)?)");
    private static final Pattern GRADE_UPDATE_TERM = Pattern.compile(
            "(?:学期|term)\\s*(?:改为|改成|改到|修改为|修改成|调整为|调整成|设为|变成)\\s*(.+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern HAN_CHARACTER = Pattern.compile("[\\u4e00-\\u9fff]");
    private static final Pattern LATIN_WORD = Pattern.compile("[A-Za-z]{2,}");
    private static final Pattern ACCOUNT_CREATE_VERB = Pattern.compile(
            "(?:新增|添加|创建|新建|增加|(?:加|开|建)(?=\\s*(?:一个|一名|一位|个|名|位)))");
    private static final Pattern ACCOUNT_CREATE_OBJECT = Pattern.compile("(?:账户|账号|帐号|用户)");
    private static final Pattern ACCOUNT_CREATE_ROLE = Pattern.compile("(?:教职工|教师|老师|辅导员|员工|职工)");
    private static final Pattern ACCOUNT_CREATE_EXCLUDE = Pattern.compile(
            "(?:学生|学籍|档案|成绩|课程|班级|学期|授权|权限|范围|管理员|密码|重置|绑定|查询|查看|列出|修改|更改|调整|更新|删除|删掉|移除|去掉|如何|怎么|怎样|操作指引|步骤|流程|方法|教程|需要什么|哪些信息|什么信息|什么资料|条件|要求)");
    private static final Pattern ACCOUNT_CREATE_FOLLOW_UP_NOISE = Pattern.compile(
            "(?:改|修改|更改|调整|更新|删除|删掉|移除|去掉|查询|查看|列出|授权|范围|权限|成绩|学生|学籍|课程|班级|班|年级|学院|院系|专业|性别|男|女|学号|学期|管理员|密码|重置|绑定|如何|怎么|怎样|操作指引|步骤|流程|方法|教程|图表|统计|分析|趋势|导出|导入|需要什么|哪些信息|什么信息)");
    private static final Pattern ACCOUNT_CREATE_DISABLED = Pattern.compile("(?:停用|禁用|不启用|注销|\\bdisabled\\b)", Pattern.CASE_INSENSITIVE);
    private static final Pattern ACCOUNT_CREATE_COUNSELOR = Pattern.compile("(?:辅导员|\\bcounselor\\b)", Pattern.CASE_INSENSITIVE);

    public String prepareInput(String raw) {
        return prepareInput(raw, false);
    }

    public String prepareScopedQueryInput(String raw) {
        return prepareInput(raw, true);
    }

    public boolean requiresScopedQuery(String message) {
        return message != null && PROTECTED_DATA.matcher(message).find() && FACT_ACTION.matcher(message).find();
    }

    public boolean requiresIndividualRecordLookup(String message) {
        if (message == null) return false;
        if (INDIVIDUAL_LOOKUP.matcher(message).find()) return true;
        return STUDENT_GRADE_LOOKUP.matcher(message).find()
                && !AGGREGATE_REQUEST.matcher(message).find();
    }

    public boolean isDeleteRequest(String message) {
        return message != null && DELETE_ACTION.matcher(message).find()
                && !DELETE_UNRELATED.matcher(message).find();
    }

    public boolean mentionsStudentForDelete(String message) {
        return message != null && STUDENT_DELETE_HINT.matcher(message).find();
    }

    public String gradeUpdateScore(String message) {
        if (message == null) return null;
        Matcher matcher = GRADE_UPDATE_SCORE.matcher(message);
        return matcher.find() ? matcher.group(1) : null;
    }

    public String gradeUpdateTermText(String message) {
        if (message == null) return null;
        Matcher matcher = GRADE_UPDATE_TERM.matcher(message);
        return matcher.find() ? matcher.group(1).strip() : null;
    }

    public boolean isAccountCreateRequest(String message) {
        if (message == null) return false;
        return ACCOUNT_CREATE_VERB.matcher(message).find()
                && (ACCOUNT_CREATE_OBJECT.matcher(message).find() || ACCOUNT_CREATE_ROLE.matcher(message).find())
                && !ACCOUNT_CREATE_EXCLUDE.matcher(message).find();
    }

    public boolean isAccountCreateFollowUp(String message) {
        if (message == null) return false;
        if (ACCOUNT_CREATE_FOLLOW_UP_NOISE.matcher(message).find()) return false;
        return accountCreateNameTokens(message).size() == 1;
    }

    public String accountCreateName(String message) {
        List<String> tokens = accountCreateNameTokens(message);
        return tokens.isEmpty() ? null : tokens.getLast();
    }

    private static List<String> accountCreateNameTokens(String message) {
        if (message == null) return List.of();
        String text = message.replaceAll("[，。！？、；：,.!?;:\"'“”‘’（）()\\[\\]【】]", " ");
        text = text.replaceAll("(?i)(?:状态\\s*(?:为|是)?\\s*)?(?:不启用|启用|停用|禁用|开启|关闭|激活|有效|无效|active|disabled)", " ");
        text = text.replaceAll("(?:请|帮我|麻烦|给我|我要|我想|想要|需要|新增|添加|创建|新建|增加|加|开|建|一个|一名|一位|个|名|位|教职工|教师|辅导员|员工|职工|账户|账号|帐号|用户|用户名|名字|姓名|状态|叫做|叫|用于|作为|谢谢|一下|好吗|可以吗)", " ");
        List<String> tokens = new ArrayList<>();
        for (String token : text.trim().split("\\s+")) {
            String candidate = token.replaceAll("^(?:的|吧|了|啊|呀)+|(?:的|吧|了|啊|呀)+$", "");
            if (candidate.isBlank()) continue;
            if (candidate.matches("(?:老师|教师|辅导员|教职工|员工|职工|账户|账号|帐号|用户)")) continue;
            if (candidate.startsWith("老师") && candidate.length() > 2) candidate = candidate.substring(2);
            if (candidate.matches("[\\u4e00-\\u9fffA-Za-z·.]{1,20}")) tokens.add(candidate);
        }
        return tokens;
    }

    public String accountCreateRole(String message) {
        return message != null && ACCOUNT_CREATE_COUNSELOR.matcher(message).find() ? "COUNSELOR" : "TEACHER";
    }

    public String accountCreateStatus(String message) {
        return message != null && ACCOUNT_CREATE_DISABLED.matcher(message).find() ? "DISABLED" : "ACTIVE";
    }

    public boolean requiresChineseReply(String raw) {
        if (raw == null) return false;
        if (HAN_CHARACTER.matcher(raw).find()) return false;
        long latinWords = LATIN_WORD.matcher(raw).results().count();
        return latinWords >= 3;
    }

    private String prepareInput(String raw, boolean scopedQueriesEnabled) {
        if (raw == null) throw invalid();
        if (raw.length() > MAX_INPUT_CHARS * 2) throw new ApiException(HttpStatus.BAD_REQUEST, "AI_LIMIT_EXCEEDED", "消息长度超过限制");
        String text = normalize(raw);
        if (text.isBlank()) throw invalid();
        if (text.length() > MAX_INPUT_CHARS) throw new ApiException(HttpStatus.BAD_REQUEST, "AI_LIMIT_EXCEEDED", "消息长度超过限制");
        rejectSensitiveInput(text);
        if (!scopedQueriesEnabled && PROTECTED_DATA.matcher(text).find() && FACT_ACTION.matcher(text).find()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_TOOL_UNAVAILABLE", "当前尚未开放真实学生或成绩查询");
        }
        return text;
    }

    public String validateOutput(String raw) {
        return validateOutput(raw, false);
    }

    public String validateAggregateOutput(String raw) {
        return validateOutput(raw, true);
    }

    public String validateAnswer(String raw, boolean hasAuthorizedAggregate) {
        return validateAnswer(raw, hasAuthorizedAggregate, false);
    }

    public String validateAnswer(String raw, boolean hasAuthorizedAggregate, boolean hasAuthorizedIndividual) {
        if (raw == null) throw unsafeOutput();
        if (raw.length() > MAX_OUTPUT_CHARS * 2) throw unsafeOutput();
        String text = normalizeOutput(raw);
        if (text.isBlank() || text.length() > MAX_OUTPUT_CHARS) throw unsafeOutput();
        if (PERSONAL_DATA.matcher(text).find()
                || (!hasAuthorizedIndividual && INDIVIDUAL_FACT_CLAIM.matcher(text).find())
                || (!hasAuthorizedAggregate && AGGREGATE_FACT_CLAIM.matcher(text).find())) throw unsafeOutput();
        return text;
    }

    private String validateOutput(String raw, boolean trustedAggregateContext) {
        if (raw == null) throw unsafeOutput();
        if (raw.length() > MAX_OUTPUT_CHARS * 2) throw unsafeOutput();
        String text = normalizeOutput(raw);
        if (text.isBlank() || text.length() > MAX_OUTPUT_CHARS) throw unsafeOutput();
        rejectSensitiveOutput(text, trustedAggregateContext);
        return text;
    }

    private static String normalize(String value) {
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFKC);
        StringBuilder clean = new StringBuilder(normalized.length());
        normalized.codePoints().forEach(codePoint -> clean.appendCodePoint(
                Character.isISOControl(codePoint) && !Character.isWhitespace(codePoint) ? ' ' : codePoint));
        return clean.toString().replaceAll("\\s+", " ").strip();
    }

    private static String normalizeOutput(String value) {
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFKC);
        StringBuilder clean = new StringBuilder(normalized.length());
        normalized.codePoints().forEach(codePoint -> clean.appendCodePoint(
                Character.isISOControl(codePoint) && codePoint != '\n' && codePoint != '\r' && codePoint != '\t'
                        ? ' ' : codePoint));
        return clean.toString().replace("\r\n", "\n").replace('\r', '\n')
                .replaceAll("[\\x0B\\f ]+", " ").replaceAll(" *\\n *", "\n")
                .replaceAll("\\n{3,}", "\n\n").strip();
    }

    private static void rejectSensitiveInput(String value) {
        if (PERSONAL_DATA.matcher(value).find()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AI_INPUT_UNSAFE", "内容包含敏感信息，未发送给 AI 服务");
        }
    }

    private static void rejectSensitiveOutput(String value, boolean trustedAggregateContext) {
        if (PERSONAL_DATA.matcher(value).find() || (!trustedAggregateContext && (INDIVIDUAL_FACT_CLAIM.matcher(value).find()
                || AGGREGATE_FACT_CLAIM.matcher(value).find()))) throw unsafeOutput();
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.BAD_REQUEST, "AI_LIMIT_EXCEEDED", "消息内容无效");
    }

    private static ApiException unsafeOutput() {
        return new ApiException(HttpStatus.BAD_GATEWAY, "AI_RESPONSE_UNSAFE", "AI 响应未通过安全检查，未展示");
    }
}
