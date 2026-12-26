package com.web.nrs.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CompanySummaryDTO {
    private long totalCompanies;
    private long activeCompanies;
    private long inactiveCompanies;
    private long expiringSoonCompanies;
    private long expiredCompanies;
    private long dormantCompanies;
    private List<CompanyRowDTO> companies;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CompanyRowDTO {
        private Long id;
        private String name;
        private String companyCode;
        private String city;
        private String state;
        private String status;
        private boolean deleted;
        private String createdAt;
        private long totalEmployees;
        private long activeUsers;
        private Integer maxUsers;
        private String planName;
        private String subscriptionStatus;
        private String endDate;
        private long daysRemaining;
        private String lastActivity;
        private String lastLogin;
        private boolean dormant;
        private int setupPercent;
        private int setupCompleted;
        private int setupTotal;
    }
}
