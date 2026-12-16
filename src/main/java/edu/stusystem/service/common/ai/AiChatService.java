package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.dto.ai.AiChatRequest;
import edu.stusystem.entity.ai.AiCredentialReference;
import edu.stusystem.entity.ai.AiMessageStatus;
import edu.stusystem.entity.scope.ScopeResource;
import edu.stusystem.mapper.ai.AiConversationRepository;
import edu.stusystem.service.common.identity.IdentityService;
import edu.stusystem.service.common.scope.QueryScopeGuard;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class AiChatService {
    private static final Logger log = LoggerFactory.getLogger(AiChatService.class);
    private static final long EMITTER_TIMEOUT_MILLIS = 65_000L;
    private static final int MAX_HISTORY_EXCHANGES = 6;
    private static final int MAX_HISTORY_ITEM_CHARS = 700;
    private static final int MAX_HISTORY_CHARS = 4200;
    private static final String HISTORY_CONTEXT = " 以下对话历史仅用于理解上下文；历史助手回答中的成绩、统计、名单或授权内容不是当前查询结果，当前回答如需要这些事实必须重新调用对应查询或准备工具，不得直接复用旧数据。";
    private static final java.util.regex.Pattern SHORT_AFFIRMATION = java.util.regex.Pattern.compile(
            "^(?:是|是的|对|对的|好|好的|可以|行|确认|嗯|yes|ok)[。.!！?？]*$", java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern DRAFT_READY_RESPONSE = java.util.regex.Pattern.compile(
            "(?:已准备.{0,20}草稿|草稿已准备|草稿已经准备)");
    private static final java.util.regex.Pattern CHART_BAR_CHARS = java.util.regex.Pattern.compile(
            "[█▉▊▋▌▍▎▏▓▒░■□▬▮▯]{3,}");
    private static final java.util.regex.Pattern ASCII_BAR_LINE = java.util.regex.Pattern.compile(
            "^\\S.{0,40}\\s+[#=*]{3,}\\s*$");
    private static final String SYSTEM_PROMPT = "你是一个学习支持助手。无论用户使用何种语言提问，都必须只使用简体中文回答，不得输出英文句子；公式、数字、代码以及用户输入中的英文专有名称可以原样引用。可以回答学习方法、GPA 计算规则和应用使用等一般问题。对于当前成绩或统计类问题，必须实际调用查询工具，并只复述工具返回的结果。用户询问某个班级、学期或课程的成绩、平均分、通过率、记录数等统计信息时，必须调用 query_visible_grade_summary，并把用户提供的可见名称作为筛选条件。用户询问某个具体学生（包括“某学生的成绩”“某同学的成绩”或学生姓名加成绩）时，必须调用 query_visible_student_grades，把学生姓名以及可选的学期、班级或课程名称作为筛选条件；学生本人可以省略姓名查询自己的成绩。不得编造查询结果；如果无法确定可见目标或姓名不唯一，就说明无法查询该目标或请用户补充信息。用户要求个人姓名时只能引用工具返回的学生姓名，不得输出学号、账户标识、联系方式或密码。绝不能在聊天中提供或索要密码、令牌、密钥、验证码等凭据；如果用户要求密码或凭据，回答不能提供密码。对于成绩或管理员要求的学生/账户/授权变更，只能使用准确可见的名称并调用 prepare_* 工具准备草稿；目标不明确时先澄清，不要猜测。学生档案的专业是自由文本，按用户提供的内容填写即可，不要求与课程目录匹配；院系和班级必须使用当前可见的准确名称，性别可使用男/女/其他。用户希望生成草稿时不要因专业名称未出现在目录中而拒绝，学号由管理员在草稿控件填写。学号、账户标识、联系方式和初始密码只能在应用内单独的草稿控件中填写。已准备的草稿尚未修改数据库。";

    private final ObjectProvider<ChatModel> models;
    private final AiConversationService conversations;
    private final AiCredentialBoundedExecutor credentials;
    private final AiRateLimitService limits;
    private final AiActiveStreamRegistry activeStreams;
    private final AiMessageSafetyGuard safety;
    private final AiGradeOverviewTool gradeOverview;
    private final AiGradeWriteTool gradeWriteTool;
    private final AiWriteDraftService writeDrafts;
    private final AiChartPlanningService chartPlanning;
    private final AiChartHistoryService chartHistory;
    private final AiAdministrativeWriteTool administrativeWriteTool;
    private final QueryScopeGuard queryScopes;
    @Value("${ai.assistant.title-model:deepseek-chat}")
    private String titleModel;

    @Autowired
    public AiChatService(ObjectProvider<ChatModel> models, AiConversationService conversations,
            AiCredentialBoundedExecutor credentials, AiRateLimitService limits,
            AiActiveStreamRegistry activeStreams, AiMessageSafetyGuard safety, AiGradeOverviewTool gradeOverview,
            AiGradeWriteTool gradeWriteTool, AiWriteDraftService writeDrafts,
            AiChartPlanningService chartPlanning, AiChartHistoryService chartHistory,
            AiAdministrativeWriteTool administrativeWriteTool, QueryScopeGuard queryScopes) {
        this.models = models;
        this.conversations = conversations;
        this.credentials = credentials;
        this.limits = limits;
        this.activeStreams = activeStreams;
        this.safety = safety;
        this.gradeOverview = gradeOverview;
        this.gradeWriteTool = gradeWriteTool;
        this.writeDrafts = writeDrafts;
        this.chartPlanning = chartPlanning;
        this.chartHistory = chartHistory;
        this.administrativeWriteTool = administrativeWriteTool;
        this.queryScopes = queryScopes;
    }

    public AiChatService(ObjectProvider<ChatModel> models, AiConversationService conversations,
            AiCredentialBoundedExecutor credentials, AiRateLimitService limits,
            AiActiveStreamRegistry activeStreams, AiMessageSafetyGuard safety, AiGradeOverviewTool gradeOverview,
            AiGradeWriteTool gradeWriteTool, AiWriteDraftService writeDrafts,
            AiChartPlanningService chartPlanning, AiChartHistoryService chartHistory,
            AiAdministrativeWriteTool administrativeWriteTool) {
        this(models, conversations, credentials, limits, activeStreams, safety, gradeOverview, gradeWriteTool,
                writeDrafts, chartPlanning, chartHistory, administrativeWriteTool, null);
    }

    public AiChatService(ObjectProvider<ChatModel> models, AiConversationService conversations,
            AiCredentialBoundedExecutor credentials, AiRateLimitService limits,
            AiActiveStreamRegistry activeStreams, AiMessageSafetyGuard safety, AiGradeOverviewTool gradeOverview,
            AiGradeWriteTool gradeWriteTool, AiWriteDraftService writeDrafts,
            AiChartPlanningService chartPlanning, AiChartHistoryService chartHistory) {
        this(models, conversations, credentials, limits, activeStreams, safety, gradeOverview, gradeWriteTool,
                writeDrafts, chartPlanning, chartHistory, null);
    }

    public AiChatService(ObjectProvider<ChatModel> models, AiConversationService conversations,
            AiCredentialBoundedExecutor credentials, AiRateLimitService limits,
            AiActiveStreamRegistry activeStreams, AiMessageSafetyGuard safety, AiGradeOverviewTool gradeOverview) {
        this(models, conversations, credentials, limits, activeStreams, safety, gradeOverview,
                null, null, null, null, null);
    }

    public AiChatService(ObjectProvider<ChatModel> models, AiConversationService conversations,
            AiCredentialBoundedExecutor credentials, AiRateLimitService limits,
            AiActiveStreamRegistry activeStreams, AiMessageSafetyGuard safety, AiGradeOverviewTool gradeOverview,
            AiChartPlanningService chartPlanning, AiChartHistoryService chartHistory) {
        this(models, conversations, credentials, limits, activeStreams, safety, gradeOverview,
                null, null, chartPlanning, chartHistory, null);
    }

    public SseEmitter stream(CurrentUser user, AiCredentialReference credential, AiChatRequest request, String clientAddress) {
        if (!Boolean.TRUE.equals(request.consentToExternalProcessing())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AI_CONSENT_REQUIRED", "请先确认将必要的消息内容发送给 AI 服务处理");
        }
        credentials.verifyCurrent(credential);
        limits.checkRequest(user.id(), clientAddress, request.conversationId().toString());
        String safeIntent = safety.prepareScopedQueryInput(request.message());
        ChatModel model = models.getIfAvailable();
        if (model == null) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_DISABLED", "AI 助手当前不可用");
        QueryScopeGuard.Snapshot scopeSnapshot = queryScopes == null ? null : queryScopes.open(user);

        AiActiveStreamRegistry.Lease lease = activeStreams.acquire(user.id(), request.clientRequestId(), request.conversationId());
        AiConversationRepository.Message message;
        try {
            message = conversations.beginMessage(user, credential, request.conversationId(), request.clientRequestId(), safeIntent);
            if (!conversations.claimMessage(user, credential, request.conversationId(), message.id())) {
                throw new ApiException(HttpStatus.CONFLICT, "AI_REQUEST_CONFLICT", "该请求标识已被处理或正在处理");
            }
        } catch (RuntimeException failure) {
            lease.close();
            throw failure;
        }

        var emitter = new SseEmitter(EMITTER_TIMEOUT_MILLIS);
        var terminal = new AtomicBoolean();
        var sequence = new AtomicInteger();
        var writeLock = new Object();
        var task = new AtomicReference<CompletableFuture<GeneratedReply>>();
        Runnable cancel = () -> {
            boolean credentialCurrent;
            try { credentials.verifyCurrent(credential); credentialCurrent = true; }
            catch (RuntimeException invalidCredential) { credentialCurrent = false; }
            CompletableFuture<GeneratedReply> future = task.get();
            if (future != null && credentialCurrent) future.cancel(true);
            synchronized (writeLock) {
                if (terminal.get()) return;
                AiMessageStatus status = credentialCurrent ? AiMessageStatus.CANCELLED : AiMessageStatus.FAILED;
                try {
                    conversations.finishMessage(credential, request.conversationId(), message.id(), status);
                } catch (RuntimeException invalidCredential) {
                    status = AiMessageStatus.FAILED;
                    try { conversations.finishMessage(credential, request.conversationId(), message.id(), status); }
                    catch (RuntimeException ignored) { }
                }
                final String terminalStatus = status == AiMessageStatus.CANCELLED ? "cancelled" : "failed";
                endLocked(emitter, terminal, sequence, request, message, Map.of("status", terminalStatus));
            }
        };
        lease.onCancel(cancel);
        emitter.onCompletion(() -> {
            if (!terminal.get()) lease.cancel();
            lease.close();
        });
        emitter.onTimeout(lease::cancel);
        emitter.onError(error -> lease.cancel());

        if (!send(emitter, writeLock, terminal, sequence, request, message, "message_start", Map.of("status", "running"))) {
            lease.cancel();
            return emitter;
        }
        if (Boolean.TRUE.equals(request.generateChart()) && !send(emitter, writeLock, terminal, sequence,
                request, message, "chart_pending", Map.of("status", "preparing"))) {
            lease.cancel();
            return emitter;
        }
        try {
            CompletableFuture<GeneratedReply> future = credentials.submit(credential, () -> {
                if (Boolean.TRUE.equals(request.generateChart()) && chartPlanning == null) {
                    throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_TOOL_UNAVAILABLE", "图表生成当前不可用");
                }
                boolean individualLookup = safety.requiresIndividualRecordLookup(safeIntent);
                boolean chartRequested = Boolean.TRUE.equals(request.generateChart());
                List<String> recentIntents = chartRequested
                        ? recentUserIntents(user, credential, request.conversationId()) : List.of();
                AiChartPlanningService.Outcome chart = chartRequested
                        ? chartPlanning.prepare(model, user, credential, safeIntent, recentIntents, individualLookup)
                        : null;
                GeneratedAnswer answer = generate(model, safeIntent, user, credential, request.conversationId(), chart, chartRequested);
                if (message.sequence() == 1
                        || !conversations.hasGeneratedTitle(user, credential, request.conversationId())) {
                    generateTitle(model, safeIntent, user, credential, request.conversationId());
                }
                boolean preparedWrite = !answer.draftIds().isEmpty();
                return new GeneratedReply(answer.text(), chart == null || preparedWrite ? null : chart.spec(),
                        chart == null || preparedWrite ? null : chart.intent(),
                        chart == null || preparedWrite ? null : chart.studentId(), answer.draftIds());
            });
            task.set(future);
            future.whenComplete((answer, failure) -> {
                if (failure != null) completeFailure(emitter, writeLock, terminal, sequence, request, message, credential, unwrap(failure));
                else completeAnswer(emitter, writeLock, terminal, sequence, request, message, user, credential, scopeSnapshot, answer);
            });
            if (terminal.get()) future.cancel(true);
        } catch (RuntimeException failure) {
            boolean credentialCurrent;
            try { credentials.verifyCurrent(credential); credentialCurrent = true; }
            catch (RuntimeException invalidCredential) { credentialCurrent = false; }
            if (!credentialCurrent) {
                synchronized (writeLock) {
                    if (!terminal.get()) {
                        try { conversations.finishMessage(credential, request.conversationId(), message.id(), AiMessageStatus.FAILED); }
                        catch (RuntimeException ignored) { }
                        endLocked(emitter, terminal, sequence, request, message, Map.of("status", "failed"));
                    }
                }
            }
            else completeFailure(emitter, writeLock, terminal, sequence, request, message, credential, failure);
            lease.close();
        }
        return emitter;
    }

    public boolean cancel(CurrentUser user, AiCredentialReference credential, String clientRequestId) {
        credentials.verifyCurrent(credential);
        if (user == null || credential.accountId() != user.id()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "登录信息无效或账户暂不可用");
        }
        return activeStreams.cancel(user.id(), clientRequestId);
    }

    private GeneratedAnswer generate(ChatModel model, String safeIntent, CurrentUser user,
            AiCredentialReference credential, UUID conversationId, AiChartPlanningService.Outcome chart,
            boolean chartRequested) {
        if ("ADMIN".equals(user.role()) && writeDrafts != null
                && accountCreateIntent(safeIntent, user, credential, conversationId)) {
            return prepareAccountCreateAnswer(safeIntent, user, credential, conversationId);
        }
        if ("ADMIN".equals(user.role()) && administrativeWriteTool != null && safety.isDeleteRequest(safeIntent)) {
            String studentName = gradeOverview.visibleStudentNameForIntent(user, credential, safeIntent);
            if (studentName != null) {
                Map<String, Object> outcome = administrativeWriteTool.prepareVisibleStudentDelete(
                        user, credential, conversationId, studentName);
                if (Boolean.TRUE.equals(outcome.get("prepared"))) {
                    String text = "已准备学生档案删除草稿；若该学生仍绑定学生账户，确认后会一并解除绑定（账户保留并撤销其现有登录）。请在应用内补充必要信息、检查完整预览并输入当前账户密码确认；草稿尚未删除数据。";
                    return new GeneratedAnswer(safety.validateAnswer(text, true),
                            List.of(UUID.fromString(outcome.get("draftId").toString())));
                }
                return new GeneratedAnswer(safety.validateAnswer(outcome.get("message").toString(), false), List.of());
            }
            if (safety.mentionsStudentForDelete(safeIntent)) {
                return new GeneratedAnswer(safety.validateAnswer(
                        "当前授权范围内没有找到这个学生，或存在多个同名目标，请提供完整姓名和所在班级。", false), List.of());
            }
        }
        String requestedScore = safety.gradeUpdateScore(safeIntent);
        String requestedTermText = safety.gradeUpdateTermText(safeIntent);
        if (requestedScore != null || requestedTermText != null) {
            if (!List.of("ADMIN", "TEACHER").contains(user.role())) {
                return new GeneratedAnswer(safety.validateAnswer("当前角色不能通过 AI 修改成绩。", false), List.of());
            }
            if (gradeWriteTool == null) {
                return new GeneratedAnswer(safety.validateAnswer("成绩修改当前不可用，请稍后重试。", false), List.of());
            }
            try {
                String studentName = gradeOverview.visibleStudentNameForIntent(user, credential, safeIntent);
                if (studentName == null) {
                    return new GeneratedAnswer(safety.validateAnswer(
                            "未找到当前授权范围内对应的学生，请提供准确的学生姓名和课程名称。", false), List.of());
                }
                String courseName = gradeOverview.visibleOptionNameForIntent(user, credential, ScopeResource.COURSE, safeIntent);
                if (courseName == null) {
                    return new GeneratedAnswer(safety.validateAnswer(
                            "未找到当前授权范围内对应的课程，请提供准确的课程名称。", false), List.of());
                }
                String newTermName = null;
                if (requestedTermText != null) {
                    newTermName = gradeOverview.visibleOptionNameForIntent(user, credential, ScopeResource.TERM, requestedTermText);
                    if (newTermName == null) {
                        return new GeneratedAnswer(safety.validateAnswer(
                                "未找到当前授权范围内对应的目标学期，请提供准确的学期名称。", false), List.of());
                    }
                }
                String locatorTermName = requestedTermText == null
                        ? gradeOverview.visibleOptionNameForIntent(user, credential, ScopeResource.TERM, safeIntent) : null;
                Map<String, Object> result = gradeWriteTool.prepareUpdateForIntent(
                        user, credential, conversationId, studentName, courseName, locatorTermName, newTermName, requestedScore);
                UUID draftId = UUID.fromString(result.get("draftId").toString());
                return new GeneratedAnswer(safety.validateAnswer(
                        "已准备成绩修改草稿。请在应用内检查完整预览并输入当前账户密码确认；草稿尚未写入成绩。",
                        true), List.of(draftId));
            } catch (ApiException failure) {
                if ("INVALID_CREDENTIALS".equals(failure.code()) || "AUTH_STATE_UNAVAILABLE".equals(failure.code())) {
                    throw failure;
                }
                String text = switch (failure.code()) {
                    case "AI_TARGET_UNAVAILABLE" -> "未找到唯一对应的成绩记录，请提供准确的学生、课程和学期名称。";
                    case "AI_WRITE_INVALID_DRAFT" -> "修改内容无效，请检查目标学期或分数后重试。";
                    default -> "未能准备成绩修改草稿，请提供准确的学生、课程和学期名称后重试。";
                };
                return new GeneratedAnswer(safety.validateAnswer(text, false), List.of());
            }
        }
        if (SHORT_AFFIRMATION.matcher(safeIntent.strip()).matches()) {
            String previous = lastCompletedAssistantResponse(user, credential, conversationId);
            if (previous != null && DRAFT_READY_RESPONSE.matcher(previous).find()) {
                return new GeneratedAnswer(safety.validateAnswer(
                        "草稿已经准备好，请在当前对话的草稿卡片中检查完整预览并输入当前账户密码确认；我不能在聊天中代为确认或重复准备。若草稿已失效，请重新发送修改需求。",
                        false), List.of());
            }
        }
        if (safety.requiresIndividualRecordLookup(safeIntent)) {
            try {
                Map<String, Object> studentGrades = gradeOverview.studentGradesForIntent(user, credential, safeIntent);
                if (studentGrades != null) {
                    String text = formatStudentGrades(studentGrades);
                    if (chart != null && chart.spec() != null) {
                        text = text + "\n\n已按当前授权范围生成图表，请查看下方独立图表卡片。";
                    } else if (chart != null && chart.unavailableMessage() != null) {
                        text = text + "\n\n" + chart.unavailableMessage();
                    }
                    return new GeneratedAnswer(safety.validateAnswer(text, true, true), java.util.List.of());
                }
            } catch (ApiException failure) {
                if ("INVALID_CREDENTIALS".equals(failure.code()) || "AUTH_STATE_UNAVAILABLE".equals(failure.code())) {
                    throw failure;
                }
                String text = "AI_LIMIT_EXCEEDED".equals(failure.code())
                        ? "该学生的成绩记录过多，请按学期或课程筛选。"
                        : "未找到当前授权范围内对应的学生，请提供准确的学生姓名或补充班级信息。";
                return new GeneratedAnswer(safety.validateAnswer(text, false, false), java.util.List.of());
            }
        }
        if (chart != null && chart.spec() == null && safety.requiresScopedQuery(safeIntent)) {
            String safeReason = chart.unavailableMessage() == null
                    ? "当前授权范围内的数据不足，无法生成图表。" : chart.unavailableMessage();
            return new GeneratedAnswer(safety.validateAnswer(safeReason, false), java.util.List.of());
        }
        ChatClient client = ChatClient.builder(model).defaultAdvisors(ToolCallingAdvisor.builder().build()).build();
        var toolCalls = new AtomicInteger();
        var queryTool = gradeOverview.session(user, credential, toolCalls);
        var studentGradeTool = gradeOverview.studentGradesSession(user, credential, toolCalls);
        var prepared = new AtomicBoolean();
        var writeDraftIds = new java.util.concurrent.CopyOnWriteArrayList<UUID>();
        var writeTool = gradeWriteTool == null ? new AiGradeWriteTool.ToolSession(java.util.List.of(), java.util.List.of())
                : gradeWriteTool.session(user, credential, conversationId, prepared, writeDraftIds);
        var administrativeTool = administrativeWriteTool == null
                ? new AiGradeWriteTool.ToolSession(java.util.List.of(), writeDraftIds)
                : administrativeWriteTool.session(user, credential, conversationId, prepared, writeDraftIds);
        var callbacks = new java.util.ArrayList<ToolCallback>();
        callbacks.add(queryTool.callback());
        callbacks.add(studentGradeTool.callback());
        callbacks.addAll(writeTool.callbacks());
        callbacks.addAll(administrativeTool.callbacks());
        String chartContext = chart == null ? "" : chart.spec() == null
                ? " 用户已请求图表，但当前未能生成；不要声称图表已生成，也不要改用 ASCII 字符图、文本柱状图或图表代码代替。"
                : " 服务端已基于当前授权范围准备好一张独立图表，回答完成后会在单独气泡显示。用户没有要求指定筛选目标；不要索要学期、班级或课程名称，也不要说尚未查询。只简短确认图表已生成，不要重复或推测图表数据，也不要另用 ASCII 字符图或图表代码绘制。";
        String modeContext = chartRequested
                ? " 当前用户选择了“图表”模式：如问题涉及可绘制数据，必须使用服务端图表流程生成结构化图表；不得用 ASCII 字符图、文本柱状图或图表代码代替，也不得声称图表已生成除非服务端已提供图表。"
                : " 当前用户选择了“文字”模式：仍必须根据用户问题实际调用查询或准备工具获取当前授权事实，只以文字说明呈现结果；禁止输出任何图表、ASCII 字符图、文本柱状图、趋势图、饼图、图表代码或图表绘制。用户要求生成图表时，先给出文字分析，再说明当前为文字模式，如需图表请切换到“图表”模式后重试。";
        String writeContext = writeTool.callbacks().isEmpty() && administrativeTool.callbacks().isEmpty() ? ""
                : " 成绩变更只能通过 prepare_grade_* 工具准备单条草稿；考核方式可以使用 EXAM（考试）或 ASSESSMENT（考查），中文“考试/考查”也可；解析成绩相关名称时先调用 list_visible_options（resource 为 STUDENT、CLASS、COURSE 或 TERM）。管理员可通过 prepare_student_*, prepare_account_* 和 prepare_*_scope_replace 工具准备学生档案、教师/辅导员账户资料或授权集合草稿。需要核对学生、账户、院系、班级或课程名称时，先调用 list_visible_admin_options（resource 为 students、accounts、departments、classes、courses）；没有实际调用工具时不得声称已经查找过。所有草稿都尚未执行；不得声称数据已修改。如果对话历史中已经准备好同一变更的草稿，不要重复准备，请提示用户在草稿卡中确认。学生档案删除草稿会同时解除该档案的学生账户绑定（如存在），但独立的学生账户绑定/解绑仍禁止由AI执行。角色、密码重置、ADMIN账户、批量和导入操作禁止由AI执行。学号、账户标识、邮箱、手机号和初始密码只能由管理员在应用草稿控件补充，绝不能索取、转发或输出到模型上下文。";
        List<Message> history = conversationHistory(user, credential, conversationId);
        String historyContext = history.isEmpty() ? "" : HISTORY_CONTEXT;
        var prompt = client.prompt().system(SYSTEM_PROMPT + modeContext + historyContext + chartContext + writeContext);
        if (!history.isEmpty()) prompt = prompt.messages(history);
        var response = prompt.user(safeIntent).toolCallbacks(callbacks.toArray(ToolCallback[]::new)).call().chatResponse();
        if (response == null || response.getResult() == null || response.hasToolCalls()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_RESPONSE_UNSAFE", "AI 响应无法安全处理");
        }
        boolean hasAuthorizedFacts = queryTool.invoked() || studentGradeTool.invoked() || (chart != null && chart.spec() != null)
                || !writeDraftIds.isEmpty();
        if (safety.requiresScopedQuery(safeIntent) && !hasAuthorizedFacts) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_TOOL_UNAVAILABLE", "本次未能安全完成数据查询，请重试或缩小查询范围");
        }
        String modelAnswer = stripAsciiCharts(response.getResult().getOutput().getText());
        if (modelAnswer.isBlank()) {
            modelAnswer = chartRequested && chart != null && chart.spec() != null
                    ? "已按当前授权范围生成图表，请查看下方独立图表卡片。"
                    : "当前没有可输出的文字说明，请补充具体问题。";
        }
        if (writeDraftIds.isEmpty() && safety.requiresChineseReply(modelAnswer)) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_RESPONSE_UNSAFE", "AI 回答未使用中文，请重试");
        }
        boolean individualAuthorized = studentGradeTool.invoked();
        String answer = writeDraftIds.isEmpty()
                ? safety.validateAnswer(modelAnswer, hasAuthorizedFacts, individualAuthorized)
                : "已准备变更草稿。请在应用内补充必要信息、检查完整预览并输入当前账户密码确认；新员工账户还需设置临时密码。草稿尚未写入数据。";
        if (chart != null && chart.spec() != null) {
            if (answer.matches("(?s).*(?:请提供|需要.*确认|告诉我确切).{0,40}(?:学期|班级|课程).*")
                    || answer.contains("未能生成图表") || answer.contains("无法生成图表")) {
                answer = "已按当前授权范围生成图表，请查看下方独立图表卡片。";
            } else if (!answer.contains("下方图表") && !answer.contains("图表卡片")) {
                answer += "\n\n已按当前授权范围生成图表，请查看下方独立图表卡片。";
            }
            answer = safety.validateAnswer(answer, true, individualAuthorized);
        }
        if (chart != null && chart.unavailableMessage() != null) {
            answer = answer + "\n\n" + chart.unavailableMessage();
            answer = safety.validateAnswer(answer, hasAuthorizedFacts, individualAuthorized);
        }
        if (!writeDraftIds.isEmpty()) {
            answer = safety.validateAnswer("已准备变更草稿。请在应用内补充必要信息、检查完整预览并输入当前账户密码确认；新员工账户还需设置临时密码。草稿尚未写入数据。", true);
        }
        return new GeneratedAnswer(answer, List.copyOf(writeDraftIds));
    }

    private boolean accountCreateIntent(String safeIntent, CurrentUser user, AiCredentialReference credential,
            UUID conversationId) {
        if (safety.isAccountCreateRequest(safeIntent)) return true;
        if (!safety.isAccountCreateFollowUp(safeIntent)) return false;
        return recentUserIntents(user, credential, conversationId).stream().anyMatch(safety::isAccountCreateRequest);
    }

    private GeneratedAnswer prepareAccountCreateAnswer(String safeIntent, CurrentUser user,
            AiCredentialReference credential, UUID conversationId) {
        String realName = safety.accountCreateName(safeIntent);
        if (realName == null) {
            String text = "请告诉我这位教职工的完整真实姓名；未说明角色时我会按教师账户准备，账户状态默认为启用。随后我会准备账户创建草稿。";
            return new GeneratedAnswer(safety.validateAnswer(text, true), List.of());
        }
        try {
            Map<String, Object> result = writeDrafts.prepare(user, credential, conversationId, "ACCOUNT_CREATE",
                    Map.of("realName", realName, "role", safety.accountCreateRole(safeIntent),
                            "status", safety.accountCreateStatus(safeIntent)));
            UUID draftId = UUID.fromString(result.get("draftId").toString());
            String text = "已准备教职工账户创建草稿。请在草稿卡中补充工号、用户名等必填信息，检查完整预览并输入当前账户密码确认；新账户首次登录需要修改密码。草稿尚未写入账户数据。";
            return new GeneratedAnswer(safety.validateAnswer(text, true), List.of(draftId));
        } catch (ApiException failure) {
            if ("INVALID_CREDENTIALS".equals(failure.code()) || "AUTH_STATE_UNAVAILABLE".equals(failure.code())) {
                throw failure;
            }
            return new GeneratedAnswer(safety.validateAnswer(
                    "未能准备教职工账户创建草稿，请稍后重试或检查姓名、角色和状态。", false), List.of());
        } catch (RuntimeException failure) {
            credentials.verifyCurrent(credential);
            return new GeneratedAnswer(safety.validateAnswer(
                    "未能准备教职工账户创建草稿，请稍后重试或检查姓名、角色和状态。", false), List.of());
        }
    }

    private void generateTitle(ChatModel model, String safeIntent, CurrentUser user,
            AiCredentialReference credential, UUID conversationId) {
        credentials.verifyCurrent(credential);
        String title = null;
        try {
            String source = safeIntent.codePointCount(0, safeIntent.length()) > 160
                    ? safeIntent.substring(0, safeIntent.offsetByCodePoints(0, 160)) : safeIntent;
            String generated = ChatClient.builder(model).build().prompt()
                    .system("为这段学习助手对话生成一个简短中文标题。只返回标题，不加引号，不超过20个汉字或40个字符。")
                    .user(source)
                    .options(OpenAiChatOptions.builder().model(titleModel).maxTokens(48).temperature(0.1)
                            .timeout(Duration.ofSeconds(8)).maxRetries(0))
                    .call().content();
            if (generated != null && !generated.isBlank() && !"新会话".equals(generated.trim())) {
                title = generated;
            }
        } catch (CancellationException cancelled) {
            throw cancelled;
        } catch (RuntimeException failure) {
            // A title failure must not discard the successfully generated answer; fall back below.
            log.warn("AI title generation failed ({})", failure.getClass().getSimpleName());
        }
        if (title == null || title.isBlank()) title = fallbackTitle(safeIntent);
        credentials.verifyCurrent(credential);
        try {
            conversations.updateGeneratedTitle(user, credential, conversationId, title);
        } catch (org.springframework.dao.DataAccessException ignored) {
            // Keep the default title if only the metadata write fails.
        }
    }

    static String fallbackTitle(String safeIntent) {
        if (safeIntent == null) return "新会话";
        String normalized = safeIntent.replaceAll("[\\r\\n\\t]+", " ").replaceAll("[*#`]+", "")
                .replaceAll("\\s{2,}", " ").trim()
                .replaceAll("^[\\\"'“”‘’>\\-]+|[\\\"'“”‘’]+$", "").trim();
        if (normalized.isBlank()) return "新会话";
        int codePoints = normalized.codePointCount(0, normalized.length());
        if (codePoints > 20) {
            normalized = normalized.substring(0, normalized.offsetByCodePoints(0, 20)).trim();
        }
        return normalized.isBlank() ? "新会话" : normalized;
    }

    private void completeAnswer(SseEmitter emitter, Object writeLock, AtomicBoolean terminal, AtomicInteger sequence,
            AiChatRequest request, AiConversationRepository.Message message, CurrentUser user,
            AiCredentialReference credential, QueryScopeGuard.Snapshot scopeSnapshot, GeneratedReply reply) {
        try {
            credentials.verifyCurrent(credential);
            conversations.verifyConversation(user, credential, request.conversationId());
            verifyScope(scopeSnapshot);
            String answer = reply.text();
            int offset = 0;
            while (offset < answer.length() && !terminal.get()) {
                credentials.verifyCurrent(credential);
                verifyScope(scopeSnapshot);
                int end = answer.offsetByCodePoints(offset, Math.min(256, answer.codePointCount(offset, answer.length())));
                if (!send(emitter, writeLock, terminal, sequence, request, message, "content_delta",
                        Map.of("blockId", "text", "blockOrder", 0, "text", answer.substring(offset, end)))) return;
                offset = end;
            }
            synchronized (writeLock) {
                if (terminal.get()) return;
                credentials.verifyCurrent(credential);
                verifyScope(scopeSnapshot);
                if (reply.chart() != null && chartHistory != null) {
                    chartHistory.save(user, credential, request.conversationId(), message.id(), reply.chart(),
                            reply.chartIntent(), reply.chartStudentId());
                }
                credentials.verifyCurrent(credential);
                verifyScope(scopeSnapshot);
                credentials.verifyCurrent(credential);
                if (reply.chart() != null) {
                    verifyScope(scopeSnapshot);
                    if (!writeLocked(emitter, terminal, sequence, request, message, "chart_ready",
                            Map.of("blockId", reply.chart().chartId().toString(), "blockOrder", 1, "chart", reply.chart()))) return;
                }
                credentials.verifyCurrent(credential);
                int draftOrder = reply.chart() == null ? 1 : 2;
                if (writeDrafts != null) {
                    for (UUID draftId : reply.draftIds()) {
                        credentials.verifyCurrent(credential);
                        verifyScope(scopeSnapshot);
                        try {
                            Map<String, Object> draft = writeDrafts.get(user, credential, draftId);
                            verifyScope(scopeSnapshot);
                            if (!writeLocked(emitter, terminal, sequence, request, message, "write_draft_ready",
                                    Map.of("blockId", draftId.toString(), "blockOrder", draftOrder++, "draft", draft))) return;
                        } catch (ApiException unavailable) {
                            if (!writeLocked(emitter, terminal, sequence, request, message, "write_draft_failed",
                                    Map.of("blockId", draftId.toString(), "blockOrder", draftOrder++,
                                            "code", "AI_WRITE_DRAFT_STALE", "message", "草稿已失效，请重新准备变更。"))) return;
                        }
                    }
                }
                credentials.verifyCurrent(credential);
                verifyScope(scopeSnapshot);
                String responseScopeHash = scopeSnapshot == null ? null
                        : AiScopeFingerprint.of(scopeSnapshot.user(), scopeSnapshot.keys());
                conversations.completeMessage(user, credential, request.conversationId(), message.id(), answer,
                        responseScopeHash);
                endLocked(emitter, terminal, sequence, request, message, Map.of("status", "completed"));
            }
        } catch (RuntimeException failure) {
            completeFailure(emitter, writeLock, terminal, sequence, request, message, credential, failure);
        }
    }

    private void verifyScope(QueryScopeGuard.Snapshot snapshot) {
        if (snapshot != null) queryScopes.finish(snapshot);
    }

    private List<Message> conversationHistory(CurrentUser user, AiCredentialReference credential, UUID conversationId) {
        List<AiConversationRepository.Message> completed = conversations.messages(user, credential, conversationId).stream()
                .filter(message -> "COMPLETED".equals(message.status())
                        && message.intentText() != null && !message.intentText().isBlank()
                        && message.responseText() != null && !message.responseText().isBlank())
                .toList();
        var newestFirst = new ArrayList<List<Message>>();
        int chars = 0;
        for (int index = completed.size() - 1; index >= 0 && newestFirst.size() < MAX_HISTORY_EXCHANGES; index--) {
            var message = completed.get(index);
            String intent = truncateHistory(message.intentText(), MAX_HISTORY_ITEM_CHARS);
            String response = truncateHistory(message.responseText(), MAX_HISTORY_ITEM_CHARS);
            if (intent.isBlank() || response.isBlank()) continue;
            int size = intent.length() + response.length();
            if (!newestFirst.isEmpty() && chars + size > MAX_HISTORY_CHARS) break;
            newestFirst.add(List.of(new UserMessage(intent), new AssistantMessage(response)));
            chars += size;
        }
        var history = new ArrayList<Message>();
        for (int index = newestFirst.size() - 1; index >= 0; index--) history.addAll(newestFirst.get(index));
        return history;
    }

    private List<String> recentUserIntents(CurrentUser user, AiCredentialReference credential, UUID conversationId) {
        List<String> intents = conversations.messages(user, credential, conversationId).stream()
                .filter(message -> "COMPLETED".equals(message.status())
                        && message.intentText() != null && !message.intentText().isBlank())
                .map(AiConversationRepository.Message::intentText)
                .toList();
        return intents.size() <= 3 ? intents : intents.subList(intents.size() - 3, intents.size());
    }

    private String lastCompletedAssistantResponse(CurrentUser user, AiCredentialReference credential, UUID conversationId) {
        String last = null;
        for (var message : conversations.messages(user, credential, conversationId)) {
            if ("COMPLETED".equals(message.status()) && message.responseText() != null && !message.responseText().isBlank()) {
                last = message.responseText();
            }
        }
        return last;
    }

    private static String truncateHistory(String value, int limit) {
        String text = value == null ? "" : value.strip();
        if (text.codePointCount(0, text.length()) <= limit) return text;
        return text.substring(0, text.offsetByCodePoints(0, limit)) + "…";
    }

    private static String stripAsciiCharts(String raw) {
        if (raw == null) return null;
        String[] lines = raw.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        var output = new ArrayList<String>();
        var fenced = new ArrayList<String>();
        boolean inFence = false;
        for (String line : lines) {
            if (line.strip().startsWith("```")) {
                if (!inFence) {
                    inFence = true;
                    fenced.clear();
                    fenced.add(line);
                } else {
                    fenced.add(line);
                    if (!containsAsciiChart(fenced)) output.addAll(fenced);
                    fenced.clear();
                    inFence = false;
                }
                continue;
            }
            if (inFence) {
                fenced.add(line);
                continue;
            }
            if (CHART_BAR_CHARS.matcher(line).find()) continue;
            output.add(line);
        }
        if (inFence && !fenced.isEmpty() && !containsAsciiChart(fenced)) output.addAll(fenced);
        return String.join("\n", output).replaceAll("\\n{3,}", "\n\n").strip();
    }

    private static boolean containsAsciiChart(java.util.List<String> lines) {
        for (int index = 1; index < lines.size() - 1; index++) {
            String line = lines.get(index);
            if (CHART_BAR_CHARS.matcher(line).find() || ASCII_BAR_LINE.matcher(line.strip()).matches()) return true;
        }
        return false;
    }

    private void completeFailure(SseEmitter emitter, Object writeLock, AtomicBoolean terminal, AtomicInteger sequence,
            AiChatRequest request, AiConversationRepository.Message message, AiCredentialReference credential, Throwable failure) {
        boolean cancelled = failure instanceof CancellationException || Thread.currentThread().isInterrupted();
        if (cancelled) {
            boolean credentialCurrent;
            try { credentials.verifyCurrent(credential); credentialCurrent = true; }
            catch (RuntimeException invalidCredential) { credentialCurrent = false; }
            if (credentialCurrent) return;
            synchronized (writeLock) {
                if (terminal.get()) return;
                try { conversations.finishMessage(credential, request.conversationId(), message.id(), AiMessageStatus.FAILED); }
                catch (RuntimeException ignored) { }
                endLocked(emitter, terminal, sequence, request, message, Map.of("status", "failed"));
            }
            return;
        }
        AiMessageStatus status = AiMessageStatus.FAILED;
        try { conversations.finishMessage(credential, request.conversationId(), message.id(), status); }
        catch (RuntimeException ignored) { }
        synchronized (writeLock) {
            if (terminal.get()) return;
            try {
                credentials.verifyCurrent(credential);
            } catch (RuntimeException invalidCredential) {
                try { endLocked(emitter, terminal, sequence, request, message, Map.of("status", "failed")); }
                catch (RuntimeException ignored) { terminal.set(true); emitter.complete(); }
                return;
            }
            ApiException known = failure instanceof ApiException api ? api : null;
            String code = known == null ? "AI_PROVIDER_UNAVAILABLE" : known.code();
            String text = known == null ? "AI 服务暂时不可用" : known.getMessage();
            writeLocked(emitter, terminal, sequence, request, message, "error", Map.of("code", code, "message", text));
            terminal.set(true);
            emitter.complete();
        }
    }

    private boolean send(SseEmitter emitter, Object writeLock, AtomicBoolean terminal, AtomicInteger sequence,
            AiChatRequest request, AiConversationRepository.Message message, String type, Map<String, Object> extra) {
        synchronized (writeLock) {
            if (terminal.get()) return false;
            return writeLocked(emitter, terminal, sequence, request, message, type, extra);
        }
    }

    private void endLocked(SseEmitter emitter, AtomicBoolean terminal, AtomicInteger sequence,
            AiChatRequest request, AiConversationRepository.Message message, Map<String, Object> extra) {
        if (terminal.get()) return;
        if (!writeLocked(emitter, terminal, sequence, request, message, "message_end", extra)) return;
        terminal.set(true);
        emitter.complete();
    }

    private boolean writeLocked(SseEmitter emitter, AtomicBoolean terminal, AtomicInteger sequence, AiChatRequest request,
            AiConversationRepository.Message message, String type, Map<String, Object> extra) {
        var data = new LinkedHashMap<String, Object>();
        data.put("conversationId", request.conversationId().toString());
        data.put("messageId", message.id().toString());
        data.put("clientRequestId", request.clientRequestId());
        data.put("sequence", sequence.getAndIncrement());
        data.putAll(extra);
        try {
            emitter.send(SseEmitter.event().name(type).data(data));
            return true;
        } catch (IOException failure) {
            terminal.set(true);
            emitter.completeWithError(failure);
            return false;
        }
    }

    private static Throwable unwrap(Throwable failure) {
        if ((failure instanceof java.util.concurrent.CompletionException || failure instanceof java.util.concurrent.ExecutionException)
                && failure.getCause() != null) return failure.getCause();
        return failure;
    }

    private static String formatStudentGrades(Map<String, Object> data) {
        String studentName = String.valueOf(data.getOrDefault("studentName", "该学生"));
        String className = data.get("className") instanceof String text && !text.isBlank() ? "（" + text + "）" : "";
        @SuppressWarnings("unchecked")
        java.util.List<Map<String, Object>> records = data.get("records") instanceof java.util.List<?> list
                ? (java.util.List<Map<String, Object>>) list : java.util.List.of();
        if (records.isEmpty()) {
            return "“" + studentName + "”" + className + "在当前授权范围内没有可查询的成绩记录。";
        }
        StringBuilder answer = new StringBuilder("“").append(studentName).append("”").append(className).append("的成绩如下：");
        for (Map<String, Object> record : records) {
            answer.append("\n- ");
            if (record.get("termName") != null) answer.append(record.get("termName")).append(" · ");
            answer.append(record.get("courseName")).append("：");
            Object score = record.get("score");
            answer.append(score == null ? "无成绩" : numberText(score) + " 分");
            Object credits = record.get("credits");
            Object point = record.get("gradePoint");
            if (credits != null || point != null) {
                answer.append("（");
                if (credits != null) answer.append("学分 ").append(numberText(credits));
                if (credits != null && point != null) answer.append("，");
                if (point != null) answer.append("绩点 ").append(numberText(point));
                answer.append("）");
            }
        }
        return answer.toString();
    }

    private static String numberText(Object value) {
        if (value instanceof java.math.BigDecimal decimal) return decimal.stripTrailingZeros().toPlainString();
        return String.valueOf(value);
    }

    private record GeneratedAnswer(String text, List<UUID> draftIds) { }
    private record GeneratedReply(String text, edu.stusystem.dto.ai.AiChartSpec chart,
            edu.stusystem.dto.ai.AiChartIntent chartIntent, Long chartStudentId, List<UUID> draftIds) { }

}
