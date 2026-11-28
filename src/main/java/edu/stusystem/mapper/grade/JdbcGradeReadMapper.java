package edu.stusystem.mapper.grade;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Repository
public class JdbcGradeReadMapper implements GradeReadMapper {
    private static final String GRADE_TABLES = " FROM grade_record g JOIN student_profile s ON s.id=g.student_id JOIN course_catalog c ON c.id=g.course_id JOIN academic_term t ON t.id=g.term_id ";
    private final JdbcTemplate jdbc;

    public JdbcGradeReadMapper(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Long countGrades(GradeFilter filter) {
        QueryParts query = gradeWhere(filter);
        return jdbc.queryForObject("SELECT COUNT(*)" + GRADE_TABLES + "WHERE " + query.where(), Long.class, query.args().toArray());
    }

    @Override
    public List<Map<String, Object>> findGrades(GradeFilter filter, Integer limit, Long offset) {
        QueryParts query = gradeWhere(filter);
        String sql = "SELECT g.id,g.version,CAST(g.student_id AS CHAR) student_id,s.student_no,s.full_name,CAST(g.course_id AS CHAR) course_id,c.name course_name,CAST(g.term_id AS CHAR) term_id,t.name term_name,g.credits_snapshot,g.assessment_type,g.score_value,g.grade_point" + GRADE_TABLES + "WHERE " + query.where() + " ORDER BY s.student_no,t.academic_year,t.term_order,c.name,g.id";
        var args = new ArrayList<>(query.args());
        if (limit != null) { sql += " LIMIT ? OFFSET ?"; args.add(limit); args.add(offset); }
        return jdbc.query(sql, args.toArray(), (rs, rowNum) -> {
            var row = new java.util.LinkedHashMap<String, Object>();
            row.put("id", Long.toString(rs.getLong("id")));
            row.put("version", rs.getLong("version"));
            row.put("student_id", rs.getString("student_id"));
            row.put("student_no", rs.getString("student_no"));
            row.put("full_name", rs.getString("full_name"));
            row.put("course_id", rs.getString("course_id"));
            row.put("course_name", rs.getString("course_name"));
            row.put("term_id", rs.getString("term_id"));
            row.put("term_name", rs.getString("term_name"));
            row.put("credits_snapshot", rs.getBigDecimal("credits_snapshot"));
            row.put("assessment_type", rs.getString("assessment_type"));
            row.put("score_value", rs.getBigDecimal("score_value"));
            row.put("grade_point", rs.getBigDecimal("grade_point"));
            return row;
        });
    }

    private QueryParts gradeWhere(GradeFilter filter) {
        var conditions = new ArrayList<String>();
        var args = new ArrayList<Object>();
        if (filter.studentMissing()) return new QueryParts("1=0", List.of());
        switch (filter.role()) {
            case "ADMIN" -> conditions.add("1=1");
            case "STUDENT" -> { conditions.add("g.student_id=?"); args.add(filter.studentId()); }
            case "COUNSELOR" -> {
                conditions.add("EXISTS (SELECT 1 FROM student_profile scoped_student JOIN staff_class_scope x ON x.class_id=scoped_student.class_id WHERE scoped_student.id=g.student_id AND x.staff_account_id=?)");
                args.add(filter.accountId());
            }
            case "TEACHER" -> {
                conditions.add("EXISTS (SELECT 1 FROM student_profile scoped_student JOIN staff_class_scope x ON x.class_id=scoped_student.class_id JOIN teacher_course_scope y ON y.course_id=g.course_id WHERE scoped_student.id=g.student_id AND x.staff_account_id=? AND y.teacher_account_id=?)");
                args.add(filter.accountId()); args.add(filter.accountId());
            }
            default -> conditions.add("1=0");
        }
        if (filter.studentId() != null && !"STUDENT".equals(filter.role())) { conditions.add("g.student_id=?"); args.add(filter.studentId()); }
        if (filter.termId() != null) { conditions.add("g.term_id=?"); args.add(filter.termId()); }
        if (filter.classId() != null && !"STUDENT".equals(filter.role())) { conditions.add("s.class_id=?"); args.add(filter.classId()); }
        if (filter.courseId() != null) { conditions.add("g.course_id=?"); args.add(filter.courseId()); }
        if (filter.scoreMin() != null) { conditions.add("g.score_value>=?"); args.add(filter.scoreMin()); }
        if (filter.scoreMax() != null) { conditions.add("g.score_value<=?"); args.add(filter.scoreMax()); }
        if (filter.keyword() != null && !filter.keyword().isBlank()) {
            conditions.add("(LOWER(s.student_no) LIKE ? OR LOWER(s.full_name) LIKE ? OR LOWER(c.name) LIKE ?)");
            String pattern = "%" + filter.keyword().trim().toLowerCase() + "%";
            args.add(pattern); args.add(pattern); args.add(pattern);
        }
        return new QueryParts(String.join(" AND ", conditions), args);
    }

    @Override
    public Long lockStudentClassForUpdate(long studentId) {
        return jdbc.queryForObject("SELECT class_id FROM student_profile WHERE id=? FOR UPDATE", Long.class, studentId);
    }

    @Override
    public void lockClassForUpdate(long classId) {
        jdbc.queryForObject("SELECT id FROM academic_class WHERE id=? FOR UPDATE", Long.class, classId);
    }

    @Override
    public boolean hasStaffClassGrant(long accountId, long classId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM staff_class_scope WHERE staff_account_id=? AND class_id=?", Integer.class, accountId, classId);
        return count != null && count > 0;
    }

    @Override
    public boolean isStudentInClass(long studentId, long classId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM student_profile WHERE id=? AND class_id=?", Integer.class, studentId, classId);
        return count != null && count > 0;
    }

    @Override
    public Integer classRank(long studentId, long classId, long termId) {
        return jdbc.query("SELECT competition_rank FROM class_term_ranking WHERE student_id=? AND class_id=? AND term_id=?", rs -> rs.next() ? rs.getInt(1) : null, studentId, classId, termId);
    }

    @Override
    public List<Map<String, Object>> termOrder() {
        return jdbc.queryForList("SELECT CAST(id AS CHAR) term_id,name term_name FROM academic_term ORDER BY academic_year,term_order");
    }

    @Override
    public List<Long> adminClassIds(Long requestedClassId) {
        return requestedClassId == null ? jdbc.queryForList("SELECT id FROM academic_class ORDER BY id", Long.class) : List.of(requestedClassId);
    }

    @Override
    public List<Long> staffClassIds(long accountId, Long requestedClassId) {
        return requestedClassId == null
                ? jdbc.queryForList("SELECT class_id FROM staff_class_scope WHERE staff_account_id=? ORDER BY class_id", Long.class, accountId)
                : jdbc.queryForList("SELECT class_id FROM staff_class_scope WHERE staff_account_id=? AND class_id=?", Long.class, accountId, requestedClassId);
    }

    @Override
    public List<Map<String, Object>> rankings(long classId, Long termId) {
        if (termId != null) {
            return jdbc.queryForList("SELECT CAST(s.id AS CHAR) student_id,s.student_no,s.full_name,CAST(t.id AS CHAR) term_id,t.name term_name,ROUND(r.weighted_total/r.weight_sum,2) weighted_average,r.competition_rank FROM student_profile s LEFT JOIN class_term_ranking r ON r.student_id=s.id AND r.class_id=s.class_id AND r.term_id=? LEFT JOIN academic_term t ON t.id=? WHERE s.class_id=? ORDER BY r.competition_rank IS NULL,r.competition_rank,s.student_no", termId, termId, classId);
        }
        return jdbc.queryForList("SELECT CAST(s.id AS CHAR) student_id,s.student_no,s.full_name,CAST(t.id AS CHAR) term_id,t.name term_name,ROUND(r.weighted_total/r.weight_sum,2) weighted_average,r.competition_rank FROM academic_term t JOIN student_profile s ON s.class_id=? LEFT JOIN class_term_ranking r ON r.student_id=s.id AND r.class_id=s.class_id AND r.term_id=t.id ORDER BY t.academic_year,t.term_order,r.competition_rank IS NULL,r.competition_rank,s.student_no", classId);
    }

    private record QueryParts(String where, List<Object> args) { }
}
