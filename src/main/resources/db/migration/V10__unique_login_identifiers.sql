CREATE TEMPORARY TABLE tmp_iam_login_identifier_backfill (
  identifier VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL PRIMARY KEY,
  account_id BIGINT NOT NULL
) ENGINE=InnoDB;

DROP PROCEDURE IF EXISTS validate_iam_login_identifier_backfill;

INSERT INTO tmp_iam_login_identifier_backfill(identifier, account_id)
SELECT identifier, MIN(account_id) AS account_id FROM (
  SELECT LOWER(TRIM(username)) AS identifier, id AS account_id FROM iam_account
  UNION ALL
  SELECT LOWER(TRIM(business_no)) AS identifier, id AS account_id FROM iam_account
) normalized_identifiers
GROUP BY identifier
HAVING COUNT(DISTINCT account_id)=1;

DELIMITER //
CREATE PROCEDURE validate_iam_login_identifier_backfill()
BEGIN
  IF EXISTS (
    SELECT 1 FROM (
      SELECT identifier FROM (
        SELECT LOWER(TRIM(username)) AS identifier, id AS account_id FROM iam_account
        UNION ALL
        SELECT LOWER(TRIM(business_no)) AS identifier, id AS account_id FROM iam_account
      ) normalized_identifiers
      GROUP BY identifier HAVING COUNT(DISTINCT account_id)>1
    ) collisions
  ) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Existing cross-account login identifier collision; resolve accounts before V10 migration';
  END IF;
END//
DELIMITER ;

CALL validate_iam_login_identifier_backfill();
DROP PROCEDURE validate_iam_login_identifier_backfill;

CREATE TABLE iam_login_identifier (
  identifier VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL PRIMARY KEY,
  account_id BIGINT NOT NULL,
  CONSTRAINT fk_iam_login_identifier_account FOREIGN KEY (account_id)
    REFERENCES iam_account(id) ON DELETE CASCADE,
  KEY ix_iam_login_identifier_account (account_id)
) ENGINE=InnoDB;

INSERT INTO iam_login_identifier(identifier, account_id)
SELECT identifier, account_id FROM tmp_iam_login_identifier_backfill;

DROP TEMPORARY TABLE tmp_iam_login_identifier_backfill;

CREATE TRIGGER trg_iam_account_login_identifier_insert
AFTER INSERT ON iam_account FOR EACH ROW
BEGIN
  INSERT INTO iam_login_identifier(identifier, account_id)
  VALUES (LOWER(TRIM(NEW.username)), NEW.id);
  IF LOWER(TRIM(NEW.business_no)) <> LOWER(TRIM(NEW.username)) THEN
    INSERT INTO iam_login_identifier(identifier, account_id)
    VALUES (LOWER(TRIM(NEW.business_no)), NEW.id);
  END IF;
END;

CREATE TRIGGER trg_iam_account_login_identifier_update
AFTER UPDATE ON iam_account FOR EACH ROW
BEGIN
  IF NOT (LOWER(TRIM(NEW.username)) <=> LOWER(TRIM(OLD.username)))
      OR NOT (LOWER(TRIM(NEW.business_no)) <=> LOWER(TRIM(OLD.business_no))) THEN
    DELETE FROM iam_login_identifier WHERE account_id=NEW.id;
    INSERT INTO iam_login_identifier(identifier, account_id)
    VALUES (LOWER(TRIM(NEW.username)), NEW.id);
    IF LOWER(TRIM(NEW.business_no)) <> LOWER(TRIM(NEW.username)) THEN
      INSERT INTO iam_login_identifier(identifier, account_id)
      VALUES (LOWER(TRIM(NEW.business_no)), NEW.id);
    END IF;
  END IF;
END;
