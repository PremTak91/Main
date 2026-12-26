package com.web.nrs.service;

import com.web.nrs.dto.CompanyDashboardDTO;
import com.web.nrs.dto.CompanySummaryDTO;
import com.web.nrs.entity.CompanyEntity;

import java.time.LocalDate;
import java.util.Map;

public interface CompanyService {
    CompanyEntity createCompany(String name, String adminEmail, String adminPassword);
    CompanyEntity createCompany(Map<String, String> data);
    CompanyEntity updateCompany(Long id, String name, String status);
    CompanyEntity updateCompany(Long id, Map<String, String> data);
    CompanyDashboardDTO getCompanyDashboard(Long companyId);
    CompanyDashboardDTO getCompanyDashboard(Long companyId, String activityType, LocalDate fromDate, LocalDate toDate, int page, int size);
    CompanySummaryDTO getCompanySummaries(boolean includeDeleted);
    void updateSubscription(Long companyId, String planExtension, String customEndDate, String status);
    void updateSubscription(Long companyId, Map<String, String> data);
    void resetAdminPassword(Long companyId, Long adminUserId, String newPassword);
    void logAudit(Long companyId, String action, String summary);
    void softDeleteCompany(Long companyId);
    void restoreCompany(Long companyId);
}
