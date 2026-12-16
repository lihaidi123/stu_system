CREATE TABLE ai_conversation (
  id CHAR(36) PRIMARY KEY,
  owner_account_id BIGINT NOT NULL,
  auth_version BIGINT NOT NULL,
  credential_fingerprint CHAR(64) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  last_activity_at DATETIME(6) NOT NULL,
  expires_at DATETIME(6) NOT NULL,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT fk_ai_conversation_owner FOREIGN KEY (owner_account_id) REFERENCES iam_account(id) ON DELETE CASCADE,
  KEY ix_ai_conversation_owner_expiry (owner_account_id, expires_at),
  KEY ix_ai_conversation_owner_activity (owner_account_id, last_activity_at)
);

CREATE TABLE ai_message (
  id CHAR(36) PRIMARY KEY,
  conversation_id CHAR(36) NOT NULL,
  client_request_id VARCHAR(80) NOT NULL,
  role ENUM('USER','ASSISTANT') NOT NULL,
  status ENUM('QUEUED','RUNNING','COMPLETED','FAILED','CANCELLED') NOT NULL,
  sequence_no INT NOT NULL,
  intent_text VARCHAR(2000) NOT NULL,
  request_digest CHAR(64) NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_ai_message_conversation FOREIGN KEY (conversation_id) REFERENCES ai_conversation(id) ON DELETE CASCADE,
  UNIQUE KEY uk_ai_message_request (conversation_id, client_request_id),
  UNIQUE KEY uk_ai_message_sequence (conversation_id, sequence_no),
  KEY ix_ai_message_status_created (status, created_at)
);
