ALTER TABLE ai_message
  ADD COLUMN response_scope_hash CHAR(64) NULL AFTER response_text;
