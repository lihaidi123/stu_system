DROP PROCEDURE IF EXISTS validate_student_summary_all_scope;

DELIMITER //
CREATE PROCEDURE validate_student_summary_all_scope()
BEGIN
  IF EXISTS (SELECT 1 FROM academic_term WHERE UPPER(TRIM(code))='ALL') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Academic term code ALL is reserved for the all-terms summary scope';
  END IF;
END//
DELIMITER ;

CALL validate_student_summary_all_scope();
DROP PROCEDURE validate_student_summary_all_scope;

CREATE TABLE student_term_summary_v13 (
  student_id BIGINT NOT NULL,
  scope_key VARCHAR(24) NOT NULL,
  term_id BIGINT NULL,
  record_count INT NOT NULL,
  total_score DECIMAL(10,2) NOT NULL,
  weight_sum DECIMAL(12,3) NOT NULL,
  weighted_average DECIMAL(7,2) NULL,
  gpa DECIMAL(5,2) NULL,
  total_credits DECIMAL(8,2) NOT NULL,
  passed_credits DECIMAL(8,2) NOT NULL,
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (student_id, scope_key),
  UNIQUE KEY uk_student_term_summary_term (student_id, term_id),
  CONSTRAINT fk_student_summary_scope_student FOREIGN KEY (student_id) REFERENCES student_profile(id),
  CONSTRAINT fk_student_summary_scope_term FOREIGN KEY (term_id) REFERENCES academic_term(id),
  CONSTRAINT ck_student_summary_scope_term CHECK ((scope_key='ALL' AND term_id IS NULL) OR (scope_key<>'ALL' AND term_id IS NOT NULL))
);

INSERT INTO student_term_summary_v13
  (student_id, scope_key, term_id, record_count, total_score, weight_sum, weighted_average, gpa, total_credits, passed_credits, updated_at)
SELECT s.student_id, t.code, s.term_id, s.record_count, s.total_score, s.weight_sum,
       s.weighted_average, s.gpa, s.total_credits, s.passed_credits, s.updated_at
FROM student_term_summary s
JOIN academic_term t ON t.id=s.term_id;

DROP TABLE student_term_summary;
RENAME TABLE student_term_summary_v13 TO student_term_summary;

INSERT INTO student_term_summary
  (student_id, scope_key, term_id, record_count, total_score, weight_sum, weighted_average, gpa, total_credits, passed_credits)
SELECT student_id, 'ALL', NULL, COUNT(*), SUM(score_value),
       SUM(CASE WHEN assessment_type='EXAM' THEN credits_snapshot ELSE credits_snapshot/2 END),
       CASE WHEN SUM(CASE WHEN assessment_type='EXAM' THEN credits_snapshot ELSE credits_snapshot/2 END)=0 THEN NULL
            ELSE ROUND(SUM(score_value * CASE WHEN assessment_type='EXAM' THEN credits_snapshot ELSE credits_snapshot/2 END)
                       / SUM(CASE WHEN assessment_type='EXAM' THEN credits_snapshot ELSE credits_snapshot/2 END), 2) END,
       CASE WHEN SUM(CASE WHEN assessment_type='EXAM' THEN credits_snapshot ELSE credits_snapshot/2 END)=0 THEN NULL
            ELSE ROUND(SUM(grade_point * CASE WHEN assessment_type='EXAM' THEN credits_snapshot ELSE credits_snapshot/2 END)
                       / SUM(CASE WHEN assessment_type='EXAM' THEN credits_snapshot ELSE credits_snapshot/2 END), 2) END,
       SUM(credits_snapshot), SUM(CASE WHEN score_value>=60 THEN credits_snapshot ELSE 0 END)
FROM grade_record
GROUP BY student_id;

DELIMITER //
CREATE TRIGGER trg_academic_term_reserve_all_insert
BEFORE INSERT ON academic_term FOR EACH ROW
BEGIN
  IF UPPER(TRIM(NEW.code))='ALL' THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Academic term code ALL is reserved';
  END IF;
END//

CREATE TRIGGER trg_academic_term_reserve_all_update
BEFORE UPDATE ON academic_term FOR EACH ROW
BEGIN
  IF UPPER(TRIM(NEW.code))='ALL' THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Academic term code ALL is reserved';
  END IF;
END//
DELIMITER ;
