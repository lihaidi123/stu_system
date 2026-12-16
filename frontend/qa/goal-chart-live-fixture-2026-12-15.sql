INSERT INTO iam_account(id,business_no,username,password_hash,real_name,role) VALUES
(1,'GOAL-ADMIN','goal-admin','synthetic-only','Synthetic Admin','ADMIN'),
(2,'GOAL-TEACHER','goal-teacher','synthetic-only','Synthetic Teacher','TEACHER'),
(3,'GOAL-COUNSELOR','goal-counselor','synthetic-only','Synthetic Counselor','COUNSELOR'),
(4,'GOAL-STUDENT','goal-student','synthetic-only','Synthetic Student','STUDENT');

INSERT INTO academic_department(id,name) VALUES(10,'Synthetic Goal Department');
INSERT INTO academic_class(id,name,entry_year,department_id) VALUES
(11,'Synthetic Goal Class A',2025,10),(12,'Synthetic Goal Class B',2025,10);
INSERT INTO academic_term(id,code,name,academic_year,term_order) VALUES
(31,'GOAL-TERM-1','Synthetic Goal Term 1','2025-2026',1),
(32,'GOAL-TERM-2','Synthetic Goal Term 2','2025-2026',2);
INSERT INTO course_catalog(id,name,default_credits,department_id) VALUES
(21,'Synthetic Goal Course A',3,10),(22,'Synthetic Goal Course B',2,10);
INSERT INTO student_profile(id,student_no,full_name,gender,department_id,class_id,major,account_id) VALUES
(41,'GOAL-STUDENT-1','Synthetic Student One','OTHER',10,11,'Synthetic',4),
(42,'GOAL-STUDENT-2','Synthetic Student Two','OTHER',10,11,'Synthetic',NULL),
(43,'GOAL-STUDENT-3','Synthetic Student Three','OTHER',10,12,'Synthetic',NULL);
UPDATE iam_account SET student_id=41 WHERE id=4;
INSERT INTO staff_class_scope(staff_account_id,class_id) VALUES(2,11),(3,11);
INSERT INTO teacher_course_scope(teacher_account_id,course_id) VALUES(2,21);
INSERT INTO grade_record(id,student_id,course_id,term_id,credits_snapshot,assessment_type,score_value,grade_point,created_by) VALUES
(101,41,21,31,3,'EXAM',82,3.2,1),(102,41,22,31,2,'ASSESSMENT',90,4.0,1),
(103,42,21,31,3,'EXAM',63,1.2,1),(104,42,22,31,2,'ASSESSMENT',74,2.1,1),
(105,41,21,32,3,'EXAM',88,3.6,1),(106,41,22,32,2,'ASSESSMENT',92,4.2,1),
(107,42,21,32,3,'EXAM',78,2.6,1),(108,42,22,32,2,'ASSESSMENT',86,3.6,1),
(109,43,21,31,3,'EXAM',55,0,1),(110,43,21,32,3,'EXAM',70,2.0,1);
