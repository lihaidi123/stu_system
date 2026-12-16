CREATE TABLE ai_chart_block (
  id CHAR(36) PRIMARY KEY,
  message_id CHAR(36) NOT NULL,
  block_order INT NOT NULL,
  chart_type ENUM('LINE','BAR','DISTRIBUTION') NOT NULL,
  metric ENUM('TERM_GPA','ARITHMETIC_AVERAGE','RECORD_COUNT','PASS_RATE','SCORE_DISTRIBUTION') NOT NULL,
  group_by ENUM('TERM','COURSE','CLASS') NOT NULL,
  CONSTRAINT fk_ai_chart_block_message FOREIGN KEY (message_id) REFERENCES ai_message(id) ON DELETE CASCADE,
  UNIQUE KEY uk_ai_chart_block_order (message_id, block_order)
);
