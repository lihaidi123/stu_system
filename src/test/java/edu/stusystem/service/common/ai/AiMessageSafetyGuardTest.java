package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AiMessageSafetyGuardTest {
    private final AiMessageSafetyGuard guard = new AiMessageSafetyGuard();

    @Test
    void acceptsGeneralStudyQuestionsAndNormalizesWhitespace() {
        assertThat(guard.prepareInput("  GPA   如何计算？\n ")).isEqualTo("GPA 如何计算?");
    }

    @Test
    void blocksTargetedGradeLookupsBeforeExternalProcessing() {
        for (String message : new String[]{"查询我的成绩", "统计班级平均分", "学生排名是多少", "查这门课成绩"}) {
            assertThat(assertThrows(ApiException.class, () -> guard.prepareInput(message)).code())
                    .isEqualTo("AI_TOOL_UNAVAILABLE");
        }
    }

    @Test
    void allowsScopedGradeQuestionsAfterConsentButStillRejectsSensitiveIdentifiers() {
        assertThat(guard.prepareScopedQueryInput("统计当前授权范围的班级平均分"))
                .isEqualTo("统计当前授权范围的班级平均分");
        assertThat(assertThrows(ApiException.class,
                () -> guard.prepareScopedQueryInput("查学号 202600001 的成绩")).code())
                .isEqualTo("AI_INPUT_UNSAFE");
        assertThat(guard.requiresScopedQuery("查询当前学期的成绩概况")).isTrue();
        assertThat(guard.requiresScopedQuery("本班及格率怎样？")).isTrue();
        assertThat(guard.requiresScopedQuery("Seed Class 01班级的成绩给我")).isTrue();
        assertThat(guard.requiresScopedQuery("GPA 如何计算？")).isFalse();
    }

    @Test
    void identifiesRequestsForNamedStudentsOrIndividualGradeFacts() {
        for (String message : new String[]{"最高分的同学是谁？", "谁的成绩最好？", "告诉我某个学生的个人成绩",
                "查询学生姓名和第几名", "查他的成绩趋势", "测试学生的成绩有哪些",
                "测试学生的成绩给我", "Seed Student 100's grades"}) {
            assertThat(guard.requiresIndividualRecordLookup(message)).as(message).isTrue();
        }
        assertThat(guard.requiresIndividualRecordLookup("统计当前授权范围的平均分趋势")).isFalse();
        assertThat(guard.requiresIndividualRecordLookup("统计全体学生的成绩平均分")).isFalse();
        assertThat(guard.requiresIndividualRecordLookup("学生成绩分布")).isFalse();
        assertThat(guard.requiresIndividualRecordLookup("GPA 如何计算？")).isFalse();
    }

    @Test
    void identifiesProfileDeletionWithoutTreatingGradeOrAccountDeletionAsSuch() {
        assertThat(guard.isDeleteRequest("删除 Seed Student 098")).isTrue();
        assertThat(guard.mentionsStudentForDelete("删除 Seed Student 098")).isTrue();
        assertThat(guard.isDeleteRequest("删除 Seed Student 098 的成绩")).isFalse();
        assertThat(guard.isDeleteRequest("删除该学生的账户")).isFalse();
        assertThat(guard.isDeleteRequest("删除课程 数据结构")).isFalse();
    }

    @Test
    void identifiesExplicitGradeUpdatesWithoutMistakingTheCourseNameForADataQuery() {
        assertThat(guard.gradeUpdateScore("测试学生的数据结构成绩改为98")).isEqualTo("98");
        assertThat(guard.gradeUpdateScore("把成绩改成 98.5 分")).isEqualTo("98.5");
        assertThat(guard.gradeUpdateScore("查询数据结构成绩")).isNull();
        assertThat(guard.gradeUpdateTermText("测试学生的数据结构学期改为Seed Term 2")).isEqualTo("Seed Term 2");
        assertThat(guard.gradeUpdateTermText("查询学期列表")).isNull();
        assertThat(guard.requiresScopedQuery("测试学生的数据结构成绩改为98")).isFalse();
        assertThat(guard.requiresScopedQuery("查询数据结构成绩")).isTrue();
    }

    @Test
    void rejectsEnglishOnlyAnswersSoTheChatCanRequireChineseReplies() {
        assertThat(guard.requiresChineseReply("I can't seed grades for a class. Grade changes are only possible one record at a time.")).isTrue();
        assertThat(guard.requiresChineseReply("This is a short English answer.")).isTrue();
        assertThat(guard.requiresChineseReply("已按当前授权范围生成图表，请查看下方图表卡片。")).isFalse();
        assertThat(guard.requiresChineseReply("Seed Class 01 班级的成绩我无法提供。")).isFalse();
        assertThat(guard.requiresChineseReply("stub-ok")).isFalse();
    }

    @Test
    void rejectsCredentialsContactDetailsAndLongIdentifiersInInputAndOutput() {
        for (String message : new String[]{"邮箱 a@example.com", "电话 13800138000", "Bearer abcdefghijklmnop",
                "密码=abc123!", "学生号 202600001"}) {
            assertThat(assertThrows(ApiException.class, () -> guard.prepareInput(message)).code()).isEqualTo("AI_INPUT_UNSAFE");
            assertThat(assertThrows(ApiException.class, () -> guard.validateOutput(message)).code())
                    .isEqualTo("AI_RESPONSE_UNSAFE");
        }
    }

    @Test
    void rejectsFabricatedPersonalGradeClaimsButAllowsFormulaExplanations() {
        assertThat(guard.validateOutput("GPA is calculated as weighted points divided by credits."))
                .contains("weighted points");
        for (String answer : new String[]{"Your GPA is 3.8.", "你的成绩是 92 分。", "班级平均分为 86.5。"}) {
            assertThat(assertThrows(ApiException.class, () -> guard.validateOutput(answer)).code())
                    .isEqualTo("AI_RESPONSE_UNSAFE");
        }
        assertThat(guard.validateAggregateOutput("{\"weightedAverage\":86.5,\"passRate\":92.0}"))
                .contains("weightedAverage");
        assertThat(guard.validateAnswer("当前班级平均分为 86.5。", true)).contains("86.5");
        assertThat(assertThrows(ApiException.class,
                () -> guard.validateAnswer("当前班级平均分为 86.5。", false)).code()).isEqualTo("AI_RESPONSE_UNSAFE");
        assertThat(assertThrows(ApiException.class,
                () -> guard.validateAggregateOutput("{\"score\":92,\"student_id\":\"202600001\"}")).code())
                .isEqualTo("AI_RESPONSE_UNSAFE");
        assertThat(assertThrows(ApiException.class,
                () -> guard.validateAnswer("你的成绩是 92 分。", true)).code()).isEqualTo("AI_RESPONSE_UNSAFE");
        assertThat(guard.validateAnswer("测试学生的成绩为 92 分。", true, true)).contains("92");
        assertThat(guard.validateAnswer("你的成绩是 92 分。", true, true)).contains("92");
        assertThat(assertThrows(ApiException.class,
                () -> guard.validateAnswer("测试学生的成绩为 92 分。", true)).code()).isEqualTo("AI_RESPONSE_UNSAFE");
    }

    @Test
    void rejectsBlankAndOversizedText() {
        assertThrows(ApiException.class, () -> guard.prepareInput(" \n "));
        assertThat(assertThrows(ApiException.class, () -> guard.prepareInput("x".repeat(2001))).code())
                .isEqualTo("AI_LIMIT_EXCEEDED");
    }

    @Test
    void preservesMarkdownLineStructureWhileNormalizingUnsafeControls() {
        String answer = guard.validateAnswer("GPA\r\n\r\n**公式**\r\n- 按学分加权\r\n\r\n| 指标 | 数值 |\r\n|---|---|\r\n| 平均分 | 90 |\r\n分数区间\t人数", false);
        assertThat(answer).isEqualTo("GPA\n\n**公式**\n- 按学分加权\n\n| 指标 | 数值 |\n|---|---|\n| 平均分 | 90 |\n分数区间\t人数");
    }

    @Test
    void extractsStaffAccountCreationNameRoleAndStatus() {
        assertThat(guard.isAccountCreateRequest("新增一个教职工账户 李老师")).isTrue();
        assertThat(guard.accountCreateName("新增一个教职工账户 李老师")).isEqualTo("李老师");
        assertThat(guard.accountCreateRole("新增一个教职工账户 李老师")).isEqualTo("TEACHER");
        assertThat(guard.accountCreateStatus("新增一个教职工账户 李老师")).isEqualTo("ACTIVE");

        assertThat(guard.accountCreateName("新增一个辅导员账户 赵老师 停用")).isEqualTo("赵老师");
        assertThat(guard.accountCreateRole("新增一个辅导员账户 赵老师 停用")).isEqualTo("COUNSELOR");
        assertThat(guard.accountCreateStatus("新增一个辅导员账户 赵老师 停用")).isEqualTo("DISABLED");
        assertThat(guard.accountCreateName("新增一个教师账户 李明 状态为停用")).isEqualTo("李明");
        assertThat(guard.accountCreateStatus("新增一个教师账户 李明 不启用")).isEqualTo("DISABLED");

        assertThat(guard.isAccountCreateRequest("我要新增一个老师")).isTrue();
        assertThat(guard.accountCreateName("我要新增一个老师")).isNull();
        assertThat(guard.isAccountCreateRequest("新增一个教师账户需要什么信息")).isFalse();
        assertThat(guard.isAccountCreateRequest("如何新增一个教师账户")).isFalse();
        assertThat(guard.isAccountCreateRequest("新增一个管理员账户 李老师")).isFalse();
        assertThat(guard.isAccountCreateRequest("新增一个学生档案")).isFalse();
        assertThat(guard.isAccountCreateRequest("我要改一下张老师的班级可见范围")).isFalse();
        assertThat(guard.isAccountCreateFollowUp("王老师 启用")).isTrue();
        assertThat(guard.isAccountCreateFollowUp("王老师")).isTrue();
        assertThat(guard.isAccountCreateFollowUp("刘三 男 计算机 计算机")).isFalse();
        assertThat(guard.isAccountCreateFollowUp("1班 信息工程学院")).isFalse();
        assertThat(guard.isAccountCreateFollowUp("我要改一下张老师的班级可见范围")).isFalse();
        assertThat(guard.isAccountCreateFollowUp("删除王老师账户")).isFalse();
    }
}
