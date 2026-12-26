package com.web.nrs.dto;

import com.web.nrs.entity.CompanyEntity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Data
public class CompanyDashboardDTO {
    private CompanyEntity company;
    private AdminUserDTO primaryAdmin;
    private List<AdminUserDTO> admins;

    // Core counts & seat usage
    private long totalEmployees;
    private long activeEmployees;
    private long inactiveEmployees;
    private long activeUsers;
    private Integer maxUsers;
    private long attendanceToday;

    // Business metrics
    private long solarSites;
    private Map<String, Long> siteStatusBreakdown;
    private long inquiries;
    private long inquiriesThisMonth;
    private long quotations;
    private long quotationsThisMonth;
    private BigDecimal quotationsAmountThisMonth;
    private long expenses;
    private long expensesThisMonth;
    private BigDecimal expensesAmountThisMonth;
    private long pendingLeaves;
    private long pendingManualTimesheets;

    // Activity / Health
    private String lastLogin;
    private String lastActivity;
    private boolean dormant;
    private long daysSinceLastActivity;

    // Setup checklist
    private List<ChecklistItemDTO> setupChecklist;
    private int setupCompletedCount;
    private int setupTotalCount;
    private int setupPercent;

    // Subscription & history
    private SubscriptionDTO subscription;
    private List<SubscriptionHistoryDTO> subscriptionHistory;

    // Modules & Audit
    private List<ModuleDTO> modules;
    private List<AuditLogDTO> auditLogs;

    // Filterable / paginated activity stream
    private List<ActivityDTO> recentActivities;
    private int activityPage;
    private int activitySize;
    private int activityTotal;
    private int activityTotalPages;

    private boolean deleted;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AdminUserDTO {
        private Long id;
        private Long employeeId;
        private String fullName;
        private String phone;
        private String username;
        private String role;
        private String loginTime;
    }

    @Data
    public static class SubscriptionDTO {
        private Long id;
        private String planName;
        private String status;
        private String startDate;
        private String endDate;
        private long daysRemaining;
        private BigDecimal amount;
        private String paymentStatus;
        private String paymentNotes;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SubscriptionHistoryDTO {
        private Long id;
        private String planName;
        private String status;
        private String previousEndDate;
        private String newEndDate;
        private BigDecimal amount;
        private String paymentStatus;
        private String paymentMode;
        private String notes;
        private String changedBy;
        private String createdAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ChecklistItemDTO {
        private String key;
        private String label;
        private boolean completed;
        private String detail;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AuditLogDTO {
        private Long id;
        private String action;
        private String summary;
        private String performedBy;
        private String createdAt;
    }

    @Data
    public static class ModuleDTO {
        private String code;
        private boolean enabled;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ActivityDTO {
        private String description;
        private String type;
        private String timestamp;
        private String icon;
        private String badgeClass;
    }
}
