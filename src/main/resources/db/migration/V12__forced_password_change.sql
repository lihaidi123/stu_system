ALTER TABLE iam_account
  ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE AFTER auth_version;
