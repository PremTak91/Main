-- ============================================================================
-- NRS MULTI-TENANCY CONSOLIDATED PRODUCTION MIGRATION SCRIPT (DBEAVER READY)
-- ============================================================================
-- Database: Run directly in DBeaver against your production database
-- No stored procedures, no DELIMITER commands - 100% Standard SQL
-- ============================================================================

-- ----------------------------------------------------------------------------
-- STEP 1: Create Core Multi-Tenancy Tables
-- ----------------------------------------------------------------------------

-- 1.1 Companies Table (with all branding, bank details, copyright & policies)
CREATE TABLE IF NOT EXISTS `companies` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `name` VARCHAR(255) NOT NULL,
  `status` VARCHAR(50) DEFAULT 'ACTIVE',
  `logo` VARCHAR(500) NULL,
  `email` VARCHAR(255) NULL,
  `phone` VARCHAR(50) NULL,
  `website` VARCHAR(255) NULL,
  `address` TEXT NULL,
  `tagline` VARCHAR(255) NULL,
  `copyright_text` VARCHAR(255) NULL,
  `bank_name` VARCHAR(255) NULL,
  `account_name` VARCHAR(255) NULL,
  `account_no` VARCHAR(100) NULL,
  `ifsc_code` VARCHAR(50) NULL,
  `branch` VARCHAR(255) NULL,
  `policy_doc` VARCHAR(500) NULL,
  `deleted` BOOLEAN NOT NULL DEFAULT FALSE,
  `deleted_at` DATETIME NULL,
  `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 1.2 Company Subscriptions Table
CREATE TABLE IF NOT EXISTS `company_subscriptions` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `company_id` BIGINT NOT NULL,
  `plan_name` VARCHAR(100) NOT NULL,
  `status` VARCHAR(50) NOT NULL,
  `start_date` DATE NOT NULL,
  `end_date` DATE NOT NULL,
  `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  CONSTRAINT `fk_comp_sub_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 1.3 Company Modules Table
CREATE TABLE IF NOT EXISTS `company_modules` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `company_id` BIGINT NOT NULL,
  `module_code` VARCHAR(50) NOT NULL,
  `enabled` BOOLEAN NOT NULL DEFAULT TRUE,
  `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_company_module` (`company_id`, `module_code`),
  CONSTRAINT `fk_comp_mod_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- STEP 2: Initialize Default Company (ID = 1, NRS Group), Subscription & Modules
-- ----------------------------------------------------------------------------

-- Insert Default Company 1 if not exists, or update default branding
INSERT INTO `companies` (
    `id`, `name`, `status`, `logo`, `email`, `phone`, `website`, 
    `address`, `tagline`, `copyright_text`, `bank_name`, `account_name`, 
    `account_no`, `ifsc_code`, `branch`
)
VALUES (
    1, 
    'NRS Group', 
    'ACTIVE', 
    '/images/NRS_brand.png', 
    'info.nrssolarsolution@gmail.com', 
    '+91-8866389038', 
    'www.nrssolarsolution.com', 
    'HP petrol pump, Shyam business park, 12, Aslali, Ahmedabad, Gujarat 382427', 
    'Your Trusted Solar Partner in Gujarat', 
    'Copyright © 2026 NRS Group. All rights reserved.', 
    'KALUPUR COMMERCIAL CO-OP BANK LTD', 
    'NRS SOLAR SOLUTION', 
    '01920102458', 
    'KCCBOISP019', 
    'ISANPUR AHMEDABAD'
)
ON DUPLICATE KEY UPDATE 
    `name` = IFNULL(NULLIF(`name`, ''), VALUES(`name`)),
    `logo` = IFNULL(`logo`, VALUES(`logo`)),
    `email` = IFNULL(`email`, VALUES(`email`)),
    `phone` = IFNULL(`phone`, VALUES(`phone`)),
    `website` = IFNULL(`website`, VALUES(`website`)),
    `address` = IFNULL(`address`, VALUES(`address`)),
    `tagline` = IFNULL(`tagline`, VALUES(`tagline`)),
    `copyright_text` = IFNULL(`copyright_text`, VALUES(`copyright_text`)),
    `bank_name` = IFNULL(`bank_name`, VALUES(`bank_name`)),
    `account_name` = IFNULL(`account_name`, VALUES(`account_name`)),
    `account_no` = IFNULL(`account_no`, VALUES(`account_no`)),
    `ifsc_code` = IFNULL(`ifsc_code`, VALUES(`ifsc_code`)),
    `branch` = IFNULL(`branch`, VALUES(`branch`));

-- Backfill 1 Year subscription for company 1 (if no subscription exists)
INSERT INTO `company_subscriptions` (`company_id`, `plan_name`, `status`, `start_date`, `end_date`, `created_at`, `updated_at`)
SELECT 
    id, 
    '1 Year', 
    'ACTIVE', 
    IFNULL(DATE(created_at), CURDATE()), 
    DATE_ADD(IFNULL(DATE(created_at), CURDATE()), INTERVAL 1 YEAR),
    NOW(),
    NOW()
FROM `companies`
WHERE id NOT IN (SELECT company_id FROM `company_subscriptions`);

-- Backfill all 11 core modules as ENABLED for company 1
INSERT IGNORE INTO `company_modules` (`company_id`, `module_code`, `enabled`)
SELECT c.id, m.module_code, TRUE
FROM `companies` c
CROSS JOIN (
    SELECT 'EMPLOYEES' AS module_code UNION ALL
    SELECT 'ATTENDANCE' UNION ALL
    SELECT 'ATTENDANCE_PUNCH' UNION ALL
    SELECT 'POST_ACTIVITY' UNION ALL
    SELECT 'LEAVE' UNION ALL
    SELECT 'EXPENSES' UNION ALL
    SELECT 'QUOTATIONS' UNION ALL
    SELECT 'INQUIRIES' UNION ALL
    SELECT 'SOLAR_SITES' UNION ALL
    SELECT 'WORK_UPDATES' UNION ALL
    SELECT 'DOCUMENTS'
) m;

-- ----------------------------------------------------------------------------
-- STEP 3: Add `company_id` to All Tenant Tables
-- ----------------------------------------------------------------------------
ALTER TABLE `employeeinfo` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;
ALTER TABLE `user_login` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;
ALTER TABLE `inquiry` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;
ALTER TABLE `expenses` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;
ALTER TABLE `documents` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;
ALTER TABLE `work_logs` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;
ALTER TABLE `site_details` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;
ALTER TABLE `site_photos` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;
ALTER TABLE `quotation_logs` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;
ALTER TABLE `post_activity` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;
ALTER TABLE `post_comments` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;
ALTER TABLE `post_likes` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;
ALTER TABLE `employee_attendance` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;
ALTER TABLE `employee_leave` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;
ALTER TABLE `manual_timesheet_requests` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;
ALTER TABLE `branchmaster` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;
ALTER TABLE `designation` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;
ALTER TABLE `holidays` ADD COLUMN `company_id` BIGINT NOT NULL DEFAULT 1;

-- ----------------------------------------------------------------------------
-- STEP 4: Backfill All Existing Records to Company 1
-- ----------------------------------------------------------------------------
UPDATE `employeeinfo` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;
UPDATE `user_login` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;
UPDATE `inquiry` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;
UPDATE `expenses` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;
UPDATE `documents` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;
UPDATE `work_logs` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;
UPDATE `site_details` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;
UPDATE `site_photos` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;
UPDATE `quotation_logs` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;
UPDATE `post_activity` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;
UPDATE `post_comments` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;
UPDATE `post_likes` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;
UPDATE `employee_attendance` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;
UPDATE `employee_leave` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;
UPDATE `manual_timesheet_requests` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;
UPDATE `branchmaster` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;
UPDATE `designation` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;
UPDATE `holidays` SET `company_id` = 1 WHERE `company_id` IS NULL OR `company_id` = 0;

-- ----------------------------------------------------------------------------
-- STEP 5: Add Foreign Keys to Link Tenant Data to `companies(id)`
-- ----------------------------------------------------------------------------
ALTER TABLE `employeeinfo` ADD CONSTRAINT `fk_emp_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`);
ALTER TABLE `user_login` ADD CONSTRAINT `fk_user_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`);
ALTER TABLE `inquiry` ADD CONSTRAINT `fk_inquiry_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`);
ALTER TABLE `expenses` ADD CONSTRAINT `fk_expenses_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`);
ALTER TABLE `documents` ADD CONSTRAINT `fk_documents_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`);
ALTER TABLE `work_logs` ADD CONSTRAINT `fk_worklogs_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`);
ALTER TABLE `site_details` ADD CONSTRAINT `fk_sitedetails_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`);
ALTER TABLE `site_photos` ADD CONSTRAINT `fk_sitephotos_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`);
ALTER TABLE `quotation_logs` ADD CONSTRAINT `fk_quotation_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`);
ALTER TABLE `post_activity` ADD CONSTRAINT `fk_post_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`);
ALTER TABLE `post_comments` ADD CONSTRAINT `fk_comments_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`);
ALTER TABLE `employee_attendance` ADD CONSTRAINT `fk_attendance_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`);
ALTER TABLE `employee_leave` ADD CONSTRAINT `fk_leave_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`);
ALTER TABLE `manual_timesheet_requests` ADD CONSTRAINT `fk_mtr_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`);
ALTER TABLE `branchmaster` ADD CONSTRAINT `fk_branch_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`);
ALTER TABLE `designation` ADD CONSTRAINT `fk_designation_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`);
ALTER TABLE `holidays` ADD CONSTRAINT `fk_holidays_company` FOREIGN KEY (`company_id`) REFERENCES `companies`(`id`);

-- ----------------------------------------------------------------------------
-- STEP 6: Add Performance Indexes for Multi-Tenant Queries
-- ----------------------------------------------------------------------------
CREATE INDEX `idx_employeeinfo_company` ON `employeeinfo`(`company_id`);
CREATE INDEX `idx_user_login_company` ON `user_login`(`company_id`);
CREATE INDEX `idx_inquiry_company` ON `inquiry`(`company_id`);
CREATE INDEX `idx_site_details_company` ON `site_details`(`company_id`);
CREATE INDEX `idx_quotation_company` ON `quotation_logs`(`company_id`);
CREATE INDEX `idx_expenses_company` ON `expenses`(`company_id`);
CREATE INDEX `idx_attendance_company` ON `employee_attendance`(`company_id`);
CREATE INDEX `idx_leave_company` ON `employee_leave`(`company_id`);

-- ----------------------------------------------------------------------------
-- STEP 7: Company Enhancements, Subscription History & Audit Log
-- ----------------------------------------------------------------------------
ALTER TABLE `companies`
  ADD COLUMN `company_code` VARCHAR(20) NULL,
  ADD COLUMN `gst_number` VARCHAR(30) NULL,
  ADD COLUMN `pan_number` VARCHAR(20) NULL,
  ADD COLUMN `city` VARCHAR(100) NULL,
  ADD COLUMN `state` VARCHAR(100) NULL,
  ADD COLUMN `pincode` VARCHAR(20) NULL,
  ADD COLUMN `support_email` VARCHAR(255) NULL,
  ADD COLUMN `support_phone` VARCHAR(50) NULL,
  ADD COLUMN `default_branch` VARCHAR(100) NULL,
  ADD COLUMN `max_users` INT NULL;

UPDATE `companies`
SET `company_code` = 'NRS'
WHERE `id` = 1 AND (`company_code` IS NULL OR TRIM(`company_code`) = '');

ALTER TABLE `company_subscriptions`
  ADD COLUMN `amount` DECIMAL(12,2) NULL,
  ADD COLUMN `payment_status` VARCHAR(30) DEFAULT 'TRIAL',
  ADD COLUMN `payment_notes` VARCHAR(500) NULL;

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

-- Backfill initial subscription history for existing companies
INSERT INTO `company_subscription_history`
  (`company_id`, `plan_name`, `status`, `previous_end_date`, `new_end_date`, `amount`, `payment_status`, `notes`, `changed_by`, `created_at`)
SELECT
  s.`company_id`, s.`plan_name`, s.`status`, NULL, s.`end_date`, s.`amount`,
  COALESCE(s.`payment_status`, 'ACTIVE'), 'Existing subscription (backfilled)', 'system', NOW()
FROM `company_subscriptions` s
WHERE s.`company_id` NOT IN (SELECT DISTINCT `company_id` FROM `company_subscription_history`);

-- Verification message
SELECT 'Multi-tenancy migration completed successfully!' AS `Status`;
