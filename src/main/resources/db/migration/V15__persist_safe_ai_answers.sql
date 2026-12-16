ALTER TABLE ai_message
  ADD COLUMN response_text MEDIUMTEXT NULL AFTER intent_text;
