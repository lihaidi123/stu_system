ALTER TABLE iam_account
  ADD COLUMN deleted_at DATETIME(6) NULL AFTER student_id;
