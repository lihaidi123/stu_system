CREATE TABLE ai_write_draft (
  id CHAR(36) PRIMARY KEY,
  owner_account_id BIGINT NOT NULL,
  auth_version BIGINT NOT NULL,
  credential_fingerprint CHAR(64) NOT NULL,
  conversation_id CHAR(36) NOT NULL,
  operation ENUM('GRADE_CREATE','GRADE_UPDATE','GRADE_DELETE') NOT NULL,
  canonical_payload LONGTEXT NOT NULL,
  preview_payload LONGTEXT NOT NULL,
  digest CHAR(64) NOT NULL,
  state ENUM('PREPARED','CONFIRMED','EXECUTED','INVALIDATED','EXPIRED') NOT NULL,
  created_at DATETIME(6) NOT NULL,
  expires_at DATETIME(6) NOT NULL,
  CONSTRAINT fk_ai_write_draft_owner FOREIGN KEY (owner_account_id) REFERENCES iam_account(id) ON DELETE CASCADE,
  CONSTRAINT fk_ai_write_draft_conversation FOREIGN KEY (conversation_id) REFERENCES ai_conversation(id) ON DELETE CASCADE,
  KEY ix_ai_write_draft_owner_expiry (owner_account_id, expires_at),
  KEY ix_ai_write_draft_conversation (conversation_id, created_at)
);

CREATE TABLE ai_confirmation (
  id CHAR(36) PRIMARY KEY,
  draft_id CHAR(36) NOT NULL,
  owner_account_id BIGINT NOT NULL,
  auth_version BIGINT NOT NULL,
  credential_fingerprint CHAR(64) NOT NULL,
  digest CHAR(64) NOT NULL,
  token_hash CHAR(64) NOT NULL,
  state ENUM('ACTIVE','CONSUMED','INVALIDATED','EXPIRED') NOT NULL,
  created_at DATETIME(6) NOT NULL,
  expires_at DATETIME(6) NOT NULL,
  execution_request_id VARCHAR(80) NULL,
  result_json LONGTEXT NULL,
  CONSTRAINT fk_ai_confirmation_draft FOREIGN KEY (draft_id) REFERENCES ai_write_draft(id) ON DELETE CASCADE,
  CONSTRAINT fk_ai_confirmation_owner FOREIGN KEY (owner_account_id) REFERENCES iam_account(id) ON DELETE CASCADE,
  UNIQUE KEY uk_ai_confirmation_token_hash (token_hash),
  UNIQUE KEY uk_ai_confirmation_owner_request (owner_account_id, execution_request_id),
  KEY ix_ai_confirmation_draft_state (draft_id, state, expires_at)
);
