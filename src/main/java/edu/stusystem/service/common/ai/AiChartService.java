package edu.stusystem.service.common.ai;

import edu.stusystem.common.ApiException;
import edu.stusystem.common.CurrentUser;
import edu.stusystem.dto.ai.AiChartIntent;
import edu.stusystem.dto.ai.AiChartSpec;
import edu.stusystem.entity.ai.AiCredentialReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AiChartService {
    private static final Duration TTL = Duration.ofMinutes(2);
    private static final int MAX_REFS = 512;
    private static final List<String> DISTRIBUTION_BANDS = List.of("[0,60)", "[60,70)", "[70,80)", "[80,90)", "[90,100]");
    private final AiSummarySnapshotService snapshots;
    private final AiCredentialBoundedExecutor credentials;
    private final AiRateLimitService limits;
    private final Map<UUID, ChartRef> charts = new ConcurrentHashMap<>();

    public AiChartService(AiSummarySnapshotService snapshots, AiCredentialBoundedExecutor credentials, AiRateLimitService limits) {
        this.snapshots = snapshots;
        this.credentials = credentials;
        this.limits = limits;
    }

    public synchronized AiChartSpec create(CurrentUser actor, AiCredentialReference credential, AiChartIntent intent, String clientAddress) {
        credentials.verifyCurrent(credential);
        limits.checkRequest(actor.id(), clientAddress, intent.snapshotId().toString());
        return createValidated(actor, credential, intent);
    }

    public synchronized AiChartSpec createForAssistant(CurrentUser actor, AiCredentialReference credential, AiChartIntent intent) {
        credentials.verifyCurrent(credential);
        return createValidated(actor, credential, intent);
    }

    public synchronized AiChartSpec createForHistory(CurrentUser actor, AiCredentialReference credential,
            UUID conversationId, String clientAddress, AiChartIntent.ChartType chartType,
            AiChartIntent.ChartMetric metric, AiChartIntent.ChartGroup groupBy) {
        credentials.verifyCurrent(credential);
        limits.checkRequest(actor.id(), clientAddress, conversationId.toString());
        var snapshot = snapshots.create(actor, credential, null, null, null);
        return createValidated(actor, credential, new AiChartIntent(snapshot.snapshotId(), chartType, metric, groupBy));
    }

    public synchronized AiChartSpec createForHistory(CurrentUser actor, AiCredentialReference credential,
            UUID conversationId, String clientAddress, Long studentId, AiChartIntent.ChartType chartType,
            AiChartIntent.ChartMetric metric, AiChartIntent.ChartGroup groupBy) {
        credentials.verifyCurrent(credential);
        limits.checkRequest(actor.id(), clientAddress, conversationId.toString());
        var snapshot = studentId == null
                ? snapshots.create(actor, credential, null, null, null)
                : snapshots.create(actor, credential, null, null, null, studentId);
        return createValidated(actor, credential, new AiChartIntent(snapshot.snapshotId(), chartType, metric, groupBy));
    }

    private AiChartSpec createValidated(CurrentUser actor, AiCredentialReference credential, AiChartIntent intent) {
        var snapshot = snapshots.revalidate(actor, credential, intent.snapshotId());
        validateCombination(intent, actor.role(), snapshot.metrics());
        if (number(snapshot.metrics().get("recordCount")).signum() == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AI_CHART_INSUFFICIENT_DATA", "当前授权范围内没有可绘制的成绩记录");
        }
        int termCount = rows(snapshot.metrics().get("terms")).size();
        int courseCount = rows(snapshot.metrics().get("courses")).size();
        int classCount = rows(snapshot.metrics().get("classes")).size();
        if (intent.chartType() == AiChartIntent.ChartType.LINE && termCount < 2
                || intent.groupBy() == AiChartIntent.ChartGroup.COURSE && courseCount < 2
                || intent.groupBy() == AiChartIntent.ChartGroup.CLASS && classCount < 2
                || intent.chartType() == AiChartIntent.ChartType.DISTRIBUTION && termCount == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AI_CHART_INSUFFICIENT_DATA", "当前授权范围内的数据不足以形成所需图表");
        }
        long existing = charts.values().stream().filter(ref -> ref.snapshotId().equals(intent.snapshotId())
                && ref.ownerId() == actor.id() && ref.expiresAt().isAfter(Instant.now())).count();
        if (existing >= 2) throw new ApiException(HttpStatus.BAD_REQUEST, "AI_LIMIT_EXCEEDED", "每份概览最多生成两张图表");

        AiChartSpec spec = build(snapshot, intent);
        snapshots.revalidate(actor, credential, intent.snapshotId());
        Instant now = Instant.now();
        charts.entrySet().removeIf(item -> !item.getValue().expiresAt().isAfter(now));
        charts.put(spec.chartId(), new ChartRef(intent.snapshotId(), actor.id(), actor.authVersion(), actor.role(),
                credential.credentialFingerprint(), intent, now.plus(TTL)));
        trim();
        return spec;
    }

    public AiChartSpec refresh(CurrentUser actor, AiCredentialReference credential, UUID chartId, String clientAddress) {
        credentials.verifyCurrent(credential);
        ChartRef ref = charts.get(chartId);
        if (ref == null || !ref.expiresAt().isAfter(Instant.now()) || ref.ownerId() != actor.id()
                || ref.authVersion() != actor.authVersion() || !ref.role().equals(actor.role())
                || !ref.credentialFingerprint().equals(credential.credentialFingerprint())) {
            charts.remove(chartId);
            throw unavailable();
        }
        charts.remove(chartId, ref);
        try {
            return create(actor, credential, new AiChartIntent(ref.snapshotId(), ref.intent().chartType(),
                    ref.intent().metric(), ref.intent().groupBy()), clientAddress);
        } catch (RuntimeException failure) {
            if (ref.expiresAt().isAfter(Instant.now())) charts.putIfAbsent(chartId, ref);
            throw failure;
        }
    }

    private static void validateCombination(AiChartIntent intent, String role, Map<String, Object> metrics) {
        if (intent.groupBy() == AiChartIntent.ChartGroup.CLASS) {
            if ("STUDENT".equals(role)) throw unsupported();
            if (intent.chartType() == AiChartIntent.ChartType.BAR
                    && List.of(AiChartIntent.ChartMetric.ARITHMETIC_AVERAGE,
                            AiChartIntent.ChartMetric.RECORD_COUNT, AiChartIntent.ChartMetric.PASS_RATE)
                            .contains(intent.metric())) return;
            throw unsupported();
        }
        if (intent.chartType() == AiChartIntent.ChartType.DISTRIBUTION) {
            if (intent.metric() == AiChartIntent.ChartMetric.SCORE_DISTRIBUTION
                    && intent.groupBy() == AiChartIntent.ChartGroup.TERM) return;
            throw unsupported();
        }
        if (intent.metric() == AiChartIntent.ChartMetric.SCORE_DISTRIBUTION) throw unsupported();
        if (intent.groupBy() == AiChartIntent.ChartGroup.TERM) {
            if (intent.chartType() != AiChartIntent.ChartType.LINE && intent.chartType() != AiChartIntent.ChartType.BAR) throw unsupported();
            if (intent.metric() == AiChartIntent.ChartMetric.TERM_GPA
                    && number(metrics.get("studentCount")).compareTo(BigDecimal.ONE) != 0) throw unsupported();
            return;
        }
        if (intent.groupBy() == AiChartIntent.ChartGroup.COURSE && intent.chartType() == AiChartIntent.ChartType.BAR
                && intent.metric() != AiChartIntent.ChartMetric.TERM_GPA) return;
        throw unsupported();
    }

    private static AiChartSpec build(edu.stusystem.dto.ai.AiSummarySnapshot snapshot, AiChartIntent intent) {
        var categories = new ArrayList<String>();
        var series = new ArrayList<AiChartSpec.Series>();
        if (intent.chartType() == AiChartIntent.ChartType.DISTRIBUTION) {
            var terms = rows(snapshot.metrics().get("terms"));
            if (terms.size() > 8) throw limit();
            var valuesByTerm = new ArrayList<List<BigDecimal>>();
            var recordCountsByTerm = new ArrayList<List<Long>>();
            var studentCountsByTerm = new ArrayList<List<Long>>();
            for (var term : terms) {
                var distribution = rows(term.get("scoreDistribution"));
                var values = new ArrayList<BigDecimal>();
                var recordCounts = new ArrayList<Long>();
                var studentCounts = new ArrayList<Long>();
                for (int i = 0; i < DISTRIBUTION_BANDS.size(); i++) {
                    var band = distribution.get(distribution.size() - 1 - i);
                    values.add(number(band.get("count")));
                    recordCounts.add(number(band.get("count")).longValueExact());
                    studentCounts.add(number(band.get("studentCount")).longValueExact());
                }
                valuesByTerm.add(values);
                recordCountsByTerm.add(recordCounts);
                studentCountsByTerm.add(studentCounts);
            }
            categories.addAll(DISTRIBUTION_BANDS);
            for (int i = 0; i < terms.size(); i++) {
                series.add(new AiChartSpec.Series(String.valueOf(terms.get(i).get("termName")),
                        immutable(valuesByTerm.get(i)), immutable(recordCountsByTerm.get(i)), immutable(studentCountsByTerm.get(i))));
            }
        } else {
            String rowKey = switch (intent.groupBy()) {
                case TERM -> "terms";
                case COURSE -> "courses";
                case CLASS -> "classes";
            };
            var rows = rows(snapshot.metrics().get(rowKey));
            if (rows.size() > (intent.groupBy() == AiChartIntent.ChartGroup.CLASS ? 8 : 12)) throw limit();
            var values = new ArrayList<BigDecimal>();
            var recordCounts = new ArrayList<Long>();
            var studentCounts = new ArrayList<Long>();
            for (var row : rows) {
                String categoryKey = switch (intent.groupBy()) {
                    case TERM -> "termName";
                    case COURSE -> "courseName";
                    case CLASS -> "className";
                };
                categories.add(String.valueOf(row.get(categoryKey)));
                Object raw = switch (intent.metric()) {
                    case TERM_GPA -> row.get("gpa");
                    case ARITHMETIC_AVERAGE -> row.get("averageScore");
                    case RECORD_COUNT -> row.get("recordCount");
                    case PASS_RATE -> row.get("passRate");
                    case SCORE_DISTRIBUTION -> null;
                };
                values.add(raw == null ? null : number(raw));
                recordCounts.add(number(row.get("recordCount")).longValueExact());
                studentCounts.add(number(row.get("studentCount")).longValueExact());
            }
            series.add(new AiChartSpec.Series(metricLabel(intent.metric()), immutable(values),
                    immutable(recordCounts), immutable(studentCounts)));
        }
        var warnings = intent.metric() == AiChartIntent.ChartMetric.TERM_GPA
                ? List.of("仅显示当前可见单个学生的学期 GPA；不代表班级 GPA") : List.<String>of();
        return new AiChartSpec(1, UUID.randomUUID(), UUID.randomUUID(), intent.chartType(), intent.metric(),
                title(intent), unit(intent.metric()), snapshot.scopeLabel(), immutable(categories), immutable(series), Instant.now(), warnings);
    }

    private static String title(AiChartIntent intent) {
        String dimension = switch (intent.groupBy()) {
            case TERM -> intent.metric() == AiChartIntent.ChartMetric.SCORE_DISTRIBUTION ? "按学期分布" : "按学期";
            case COURSE -> "按课程";
            case CLASS -> "按班级";
        };
        return metricLabel(intent.metric()) + dimension;
    }
    private static String metricLabel(AiChartIntent.ChartMetric metric) {
        return switch (metric) {
            case TERM_GPA -> "GPA";
            case ARITHMETIC_AVERAGE -> "平均分";
            case RECORD_COUNT -> "成绩记录数";
            case PASS_RATE -> "通过率";
            case SCORE_DISTRIBUTION -> "成绩分布";
        };
    }
    private static String unit(AiChartIntent.ChartMetric metric) {
        return switch (metric) {
            case TERM_GPA -> "GPA";
            case ARITHMETIC_AVERAGE -> "分";
            case RECORD_COUNT, SCORE_DISTRIBUTION -> "条";
            case PASS_RATE -> "%";
        };
    }
    private static BigDecimal number(Object value) {
        return value instanceof Number n ? new BigDecimal(n.toString()) : BigDecimal.ZERO;
    }
    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> rows(Object value) {
        if (!(value instanceof List<?> list)) return List.of();
        return (List<Map<String, Object>>) list;
    }
    private static <T> List<T> immutable(List<T> values) { return Collections.unmodifiableList(new ArrayList<>(values)); }
    private void trim() {
        while (charts.size() > MAX_REFS) charts.entrySet().stream()
                .min(java.util.Comparator.comparing(item -> item.getValue().expiresAt()))
                .ifPresent(item -> charts.remove(item.getKey(), item.getValue()));
    }
    private static ApiException unsupported() {
        return new ApiException(HttpStatus.BAD_REQUEST, "AI_CHART_UNSUPPORTED", "当前图表类型、指标和分组组合不受支持");
    }
    private static ApiException limit() {
        return new ApiException(HttpStatus.BAD_REQUEST, "AI_LIMIT_EXCEEDED", "图表数据过多，请缩小查询范围");
    }
    private static ApiException unavailable() {
        return new ApiException(HttpStatus.NOT_FOUND, "AI_TARGET_UNAVAILABLE", "图表不存在或已失效");
    }
    private record ChartRef(UUID snapshotId, long ownerId, long authVersion, String role, String credentialFingerprint,
            AiChartIntent intent, Instant expiresAt) {}
}
