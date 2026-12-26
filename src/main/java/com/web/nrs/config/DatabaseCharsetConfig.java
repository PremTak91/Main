package com.web.nrs.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class DatabaseCharsetConfig implements CommandLineRunner {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Override
    public void run(String... args) throws Exception {
        try {
            // Modify the specific columns explicitly to be sure
            jdbcTemplate.execute("ALTER TABLE post_activity MODIFY post_text TEXT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;");
            jdbcTemplate.execute("ALTER TABLE post_comments MODIFY comment_text TEXT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;");
            
            // Add sr_no column if it doesn't exist
            try {
                jdbcTemplate.execute("ALTER TABLE site_details ADD COLUMN IF NOT EXISTS sr_no VARCHAR(255);");
            } catch (Exception ex) {
                try {
                    jdbcTemplate.execute("ALTER TABLE site_details ADD COLUMN sr_no VARCHAR(255);");
                } catch (Exception e2) {
                    // Ignore if column already exists
                }
            }
            
            // Ensure company enhancement columns & tracking tables exist
            addColumnIfNotExists("companies", "company_code", "VARCHAR(20) NULL");
            addColumnIfNotExists("companies", "gst_number", "VARCHAR(30) NULL");
            addColumnIfNotExists("companies", "pan_number", "VARCHAR(20) NULL");
            addColumnIfNotExists("companies", "city", "VARCHAR(100) NULL");
            addColumnIfNotExists("companies", "state", "VARCHAR(100) NULL");
            addColumnIfNotExists("companies", "pincode", "VARCHAR(20) NULL");
            addColumnIfNotExists("companies", "support_email", "VARCHAR(255) NULL");
            addColumnIfNotExists("companies", "support_phone", "VARCHAR(50) NULL");
            addColumnIfNotExists("companies", "default_branch", "VARCHAR(100) NULL");
            addColumnIfNotExists("companies", "max_users", "INT NULL");
            jdbcTemplate.execute("UPDATE companies SET company_code = 'NRS' WHERE id = 1 AND (company_code IS NULL OR TRIM(company_code) = '')");

            addColumnIfNotExists("company_subscriptions", "amount", "DECIMAL(12,2) NULL");
            addColumnIfNotExists("company_subscriptions", "payment_status", "VARCHAR(30) DEFAULT 'TRIAL'");
            addColumnIfNotExists("company_subscriptions", "payment_notes", "VARCHAR(500) NULL");

            jdbcTemplate.execute(
                "CREATE TABLE IF NOT EXISTS company_subscription_history (" +
                "  id BIGINT NOT NULL AUTO_INCREMENT," +
                "  company_id BIGINT NOT NULL," +
                "  plan_name VARCHAR(100) NULL," +
                "  status VARCHAR(50) NULL," +
                "  previous_end_date DATE NULL," +
                "  new_end_date DATE NULL," +
                "  amount DECIMAL(12,2) NULL," +
                "  payment_status VARCHAR(30) NULL," +
                "  payment_mode VARCHAR(50) NULL," +
                "  notes VARCHAR(500) NULL," +
                "  changed_by VARCHAR(255) NULL," +
                "  created_at DATETIME DEFAULT CURRENT_TIMESTAMP," +
                "  PRIMARY KEY (id)," +
                "  INDEX idx_sub_hist_company (company_id)" +
                ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci"
            );

            jdbcTemplate.execute(
                "CREATE TABLE IF NOT EXISTS company_audit_logs (" +
                "  id BIGINT NOT NULL AUTO_INCREMENT," +
                "  company_id BIGINT NOT NULL," +
                "  action VARCHAR(100) NOT NULL," +
                "  summary TEXT NULL," +
                "  performed_by VARCHAR(255) NULL," +
                "  created_at DATETIME DEFAULT CURRENT_TIMESTAMP," +
                "  PRIMARY KEY (id)," +
                "  INDEX idx_comp_audit_company (company_id)" +
                ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci"
            );

            System.out.println("✅ Successfully updated database character sets and columns!");
        } catch (Exception e) {
            System.err.println("⚠️ Could not update character set or columns: " + e.getMessage());
        }
    }

    private void addColumnIfNotExists(String table, String column, String definition) {
        try {
            Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS " +
                "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?",
                Integer.class,
                table,
                column
            );
            if (count == null || count == 0) {
                jdbcTemplate.execute("ALTER TABLE `" + table + "` ADD COLUMN `" + column + "` " + definition);
            }
        } catch (Exception ignored) {
            // Ignore if table doesn't exist yet or column already exists
        }
    }
}
