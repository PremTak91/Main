-- ============================================================================
-- COMPANY CREATION, TRACKING, SUBSCRIPTION HISTORY & AUDIT LOG MIGRATION
-- ============================================================================
-- Fully idempotent for MySQL 8+ (safe to re-run)

DROP PROCEDURE IF EXISTS AddColSafe;
DELIMITER $$
CREATE PROCEDURE AddColSafe(
    IN p_table VARCHAR(64),
    IN p_column VARCHAR(64),
    IN p_definition VARCHAR(255)
)
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = p_table
          AND COLUMN_NAME = p_column
    ) THEN
        SET @sql = CONCAT('ALTER TABLE `', p_table, '` ADD COLUMN `', p_column, '` ', p_definition);
        PREPARE stmt FROM @sql;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$
DELIMITER ;

-- 1. Extend companies table
CALL AddColSafe('companies', 'company_code', 'VARCHAR(20) NULL');
CALL AddColSafe('companies', 'gst_number', 'VARCHAR(30) NULL');
CALL AddColSafe('companies', 'pan_number', 'VARCHAR(20) NULL');
CALL AddColSafe('companies', 'city', 'VARCHAR(100) NULL');
CALL AddColSafe('companies', 'state', 'VARCHAR(100) NULL');
CALL AddColSafe('companies', 'pincode', 'VARCHAR(20) NULL');
CALL AddColSafe('companies', 'support_email', 'VARCHAR(255) NULL');
CALL AddColSafe('companies', 'support_phone', 'VARCHAR(50) NULL');
CALL AddColSafe('companies', 'default_branch', 'VARCHAR(100) NULL');
CALL AddColSafe('companies', 'max_users', 'INT NULL');

-- Set default code for Company 1 (NRS)
UPDATE `companies` SET `company_code` = 'NRS' WHERE `id` = 1 AND (`company_code` IS NULL OR TRIM(`company_code`) = '');

-- 2. Extend company_subscriptions table
CALL AddColSafe('company_subscriptions', 'amount', 'DECIMAL(12,2) NULL');
CALL AddColSafe('company_subscriptions', 'payment_status', "VARCHAR(30) DEFAULT 'TRIAL'");
CALL AddColSafe('company_subscriptions', 'payment_notes', 'VARCHAR(500) NULL');

-- 3. Create company_subscription_history table
CREATE TABLE IF NOT EXISTS `company_subscription_history` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `company_id` BIGINT NOT NULL,
  `plan_name` VARCHAR(100) NULL,
  `status` VARCHAR(50) NULL,
  `previous_end_date` DATE NULL,
  `new_end_date` DATE NULL,
  `amount` DECIMAL(12,2) NULL,
  `payment_status` VARCHAR(30) NULL,
  `payment_mode` VARCHAR(50) NULL,
  `notes` VARCHAR(500) NULL,
  `changed_by` VARCHAR(255) NULL,
  `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  INDEX `idx_sub_hist_company` (`company_id`),
  CONSTRAINT `fk_sub_hist_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. Create company_audit_logs table
CREATE TABLE IF NOT EXISTS `company_audit_logs` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `company_id` BIGINT NOT NULL,
  `action` VARCHAR(100) NOT NULL,
  `summary` TEXT NULL,
  `performed_by` VARCHAR(255) NULL,
  `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  INDEX `idx_comp_audit_company` (`company_id`),
  CONSTRAINT `fk_comp_audit_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

DROP PROCEDURE IF EXISTS AddColSafe;

-- 5. Backfill initial subscription history for existing companies (idempotent)
INSERT INTO `company_subscription_history`
  (`company_id`, `plan_name`, `status`, `previous_end_date`, `new_end_date`, `amount`, `payment_status`, `notes`, `changed_by`, `created_at`)
SELECT
  s.`company_id`, s.`plan_name`, s.`status`, NULL, s.`end_date`, s.`amount`,
  COALESCE(s.`payment_status`, 'ACTIVE'), 'Existing subscription (backfilled)', 'system', NOW()
FROM `company_subscriptions` s
WHERE s.`company_id` NOT IN (SELECT DISTINCT `company_id` FROM `company_subscription_history`);

-- 6. Quick verification
SELECT `id`, `name`, `company_code`, `status` FROM `companies`;
SHOW TABLES LIKE 'company_%';
