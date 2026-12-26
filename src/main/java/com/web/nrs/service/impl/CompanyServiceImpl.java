package com.web.nrs.service.impl;

import com.web.nrs.dto.CompanyDashboardDTO;
import com.web.nrs.dto.CompanyDashboardDTO.ActivityDTO;
import com.web.nrs.dto.CompanyDashboardDTO.AdminUserDTO;
import com.web.nrs.dto.CompanyDashboardDTO.AuditLogDTO;
import com.web.nrs.dto.CompanyDashboardDTO.ChecklistItemDTO;
import com.web.nrs.dto.CompanyDashboardDTO.ModuleDTO;
import com.web.nrs.dto.CompanyDashboardDTO.SubscriptionDTO;
import com.web.nrs.dto.CompanyDashboardDTO.SubscriptionHistoryDTO;
import com.web.nrs.dto.CompanySummaryDTO;
import com.web.nrs.dto.CompanySummaryDTO.CompanyRowDTO;
import com.web.nrs.entity.*;
import com.web.nrs.repository.*;
import com.web.nrs.service.CompanyModuleService;
import com.web.nrs.service.CompanyService;
import com.web.nrs.service.EmployeeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class CompanyServiceImpl implements CompanyService {

    private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final long DORMANT_DAYS_THRESHOLD = 14L;

    @Autowired
    private CompanyRepository companyRepository;

    @Autowired
    private LoginRepository loginRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CompanySubscriptionRepository companySubscriptionRepository;

    @Autowired
    private CompanySubscriptionHistoryRepository subscriptionHistoryRepository;

    @Autowired
    private CompanyAuditLogRepository auditLogRepository;

    @Autowired
    private CompanyModuleService companyModuleService;

    @Autowired
    private EmployeeService employeeService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public CompanyEntity createCompany(String name, String adminEmail, String adminPassword) {
        Map<String, String> map = new HashMap<>();
        map.put("name", name);
        map.put("adminEmail", adminEmail);
        map.put("adminPassword", adminPassword);
        return createCompany(map);
    }

    @Override
    @Transactional
    public CompanyEntity createCompany(Map<String, String> data) {
        String name = trimOrNull(data.get("name"));
        String adminEmail = trimOrNull(data.get("adminEmail"));
        String adminPassword = data.get("adminPassword");

        // 1. Create Company
        CompanyEntity company = new CompanyEntity();
        company.setName(name);
        company.setStatus("ACTIVE");
        company.setCompanyCode(resolveCompanyCode(data.get("companyCode"), name));
        company.setGstNumber(trimOrNull(data.get("gstNumber")));
        company.setPanNumber(trimOrNull(data.get("panNumber")));
        company.setCity(trimOrNull(data.get("city")));
        company.setState(trimOrNull(data.get("state")));
        company.setPincode(trimOrNull(data.get("pincode")));
        company.setSupportEmail(trimOrNull(data.get("supportEmail")));
        company.setSupportPhone(trimOrNull(data.get("supportPhone")));
        company.setDefaultBranch(trimOrNull(data.get("defaultBranch")));
        company.setMaxUsers(parsePositiveInt(data.get("maxUsers")));

        company.setLogo(trimOrNull(data.get("logo")));
        company.setEmail(trimOrNull(data.get("email")));
        company.setPhone(trimOrNull(data.get("phone")));
        company.setWebsite(trimOrNull(data.get("website")));
        company.setAddress(trimOrNull(data.get("address")));
        company.setTagline(trimOrNull(data.get("tagline")));

        String copyright = trimOrNull(data.get("copyrightText"));
        if (copyright == null) {
            copyright = "Copyright © " + name;
        }
        company.setCopyrightText(copyright);

        company.setBankName(trimOrNull(data.get("bankName")));
        company.setAccountName(trimOrNull(data.get("accountName")));
        company.setAccountNo(trimOrNull(data.get("accountNo")));
        company.setIfscCode(trimOrNull(data.get("ifscCode")));
        company.setBranch(trimOrNull(data.get("branch")));
        company.setPolicyDoc(trimOrNull(data.get("policyDoc")));

        company = companyRepository.saveAndFlush(company);

        // 2. Create Admin Login
        LoginEntity adminLogin = new LoginEntity();
        adminLogin.setUsername(adminEmail);
        adminLogin.setPassword(passwordEncoder.encode(adminPassword));
        adminLogin.setCompanyId(company.getId());
        adminLogin.setCustomId(company.getCompanyCode() + "-ADMIN");
        adminLogin = loginRepository.saveAndFlush(adminLogin);

        // 3. Assign ADMIN role
        Optional<RoleEntity> adminRoleOpt = roleRepository.findByRoleId("ADMIN");
        if (adminRoleOpt.isPresent()) {
            RoleEntity adminRole = adminRoleOpt.get();
            UserRoleEntity userRole = new UserRoleEntity();
            UserRoleId userRoleId = new UserRoleId();
            userRoleId.setUserId(adminLogin.getId());
            userRoleId.setRoleId(adminRole.getId());

            userRole.setId(userRoleId);
            userRole.setUser(adminLogin);
            userRole.setRoles(adminRole);

            adminLogin.getUserRoles().add(userRole);
            loginRepository.saveAndFlush(adminLogin);
        }

        // 4. Create Subscription (configurable initial plan)
        String initialPlan = trimOrNull(data.get("initialPlan"));
        if (initialPlan == null) {
            initialPlan = "1 Year";
        }
        LocalDate startDate = LocalDate.now();
        LocalDate endDate = calculateEndDate(startDate, initialPlan, trimOrNull(data.get("customEndDate")));
        BigDecimal planAmount = parseBigDecimal(data.get("planAmount"));
        String paymentStatus = trimOrNull(data.get("paymentStatus"));
        if (paymentStatus == null) {
            paymentStatus = initialPlan.toLowerCase().contains("trial") ? "TRIAL" : "PENDING";
        }
        String paymentNotes = trimOrNull(data.get("paymentNotes"));

        CompanySubscriptionEntity subscription = new CompanySubscriptionEntity();
        subscription.setCompanyId(company.getId());
        subscription.setPlanName(initialPlan);
        subscription.setStatus("ACTIVE");
        subscription.setStartDate(startDate);
        subscription.setEndDate(endDate);
        subscription.setAmount(planAmount);
        subscription.setPaymentStatus(paymentStatus);
        subscription.setPaymentNotes(paymentNotes);
        companySubscriptionRepository.save(subscription);

        recordSubscriptionHistory(company.getId(), initialPlan, "ACTIVE", null, endDate,
                planAmount, paymentStatus, trimOrNull(data.get("paymentMode")),
                paymentNotes != null ? paymentNotes : "Initial subscription on company creation");

        // 5. Initialize modules (honor explicit selection if provided)
        companyModuleService.createDefaultModules(company.getId());
        String enabledModulesCsv = trimOrNull(data.get("enabledModules"));
        if (enabledModulesCsv != null) {
            Set<String> enabledSet = Arrays.stream(enabledModulesCsv.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .collect(Collectors.toSet());
            Map<String, Boolean> updates = new HashMap<>();
            for (CompanyModuleEntity mod : companyModuleService.getAllModules(company.getId())) {
                updates.put(mod.getModuleCode(), enabledSet.contains(mod.getModuleCode()));
            }
            companyModuleService.updateModules(company.getId(), updates);
        }

        // 6. Seed default designations (unless explicitly disabled)
        boolean seedDesignations = parseBooleanDefaultTrue(data.get("seedDesignations"));
        if (seedDesignations) {
            employeeService.ensureDefaultDesignations(company.getId());
        }

        // 7. Seed initial branch
        String initialBranch = company.getDefaultBranch() != null ? company.getDefaultBranch()
                : (company.getCity() != null ? company.getCity() : "Head Office");
        employeeService.ensureDefaultBranch(company.getId(), initialBranch);

        // 8. Seed default holidays (unless explicitly disabled)
        boolean copyHolidays = parseBooleanDefaultTrue(data.get("copyDefaultHolidays"));
        if (copyHolidays) {
            employeeService.ensureDefaultHolidays(company.getId());
        }

        // 9. Create root admin employee profile (default maintainer)
        employeeService.ensureRootAdminEmployee(
                company.getId(),
                trimOrNull(data.get("adminFirstName")),
                trimOrNull(data.get("adminLastName")),
                trimOrNull(data.get("adminPhone"))
        );

        // 10. Audit log
        logAudit(company.getId(), "COMPANY_CREATED",
                "Created company '" + company.getName() + "' (Code: " + company.getCompanyCode() +
                        "), Admin: " + adminEmail + ", Plan: " + initialPlan + " (expires " + endDate + ")");

        return company;
    }

    @Override
    @Transactional
    public CompanyEntity updateCompany(Long id, String name, String status) {
        Map<String, String> map = new HashMap<>();
        if (name != null) map.put("name", name);
        if (status != null) map.put("status", status);
        return updateCompany(id, map);
    }

    @Override
    @Transactional
    public CompanyEntity updateCompany(Long id, Map<String, String> data) {
        CompanyEntity company = companyRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Company not found"));

        String previousStatus = company.getStatus();
        List<String> changedFields = new ArrayList<>();

        if (data.containsKey("name") && data.get("name") != null && !data.get("name").trim().isEmpty()) {
            company.setName(data.get("name").trim());
            changedFields.add("name");
        }
        if (data.containsKey("status") && data.get("status") != null && !data.get("status").trim().isEmpty()) {
            company.setStatus(data.get("status").trim());
            changedFields.add("status");
        }
        if (data.containsKey("companyCode")) {
            company.setCompanyCode(resolveCompanyCode(data.get("companyCode"), company.getName()));
            changedFields.add("companyCode");
        }
        if (data.containsKey("gstNumber")) { company.setGstNumber(trimOrNull(data.get("gstNumber"))); changedFields.add("gstNumber"); }
        if (data.containsKey("panNumber")) { company.setPanNumber(trimOrNull(data.get("panNumber"))); changedFields.add("panNumber"); }
        if (data.containsKey("city")) { company.setCity(trimOrNull(data.get("city"))); changedFields.add("city"); }
        if (data.containsKey("state")) { company.setState(trimOrNull(data.get("state"))); changedFields.add("state"); }
        if (data.containsKey("pincode")) { company.setPincode(trimOrNull(data.get("pincode"))); changedFields.add("pincode"); }
        if (data.containsKey("supportEmail")) { company.setSupportEmail(trimOrNull(data.get("supportEmail"))); changedFields.add("supportEmail"); }
        if (data.containsKey("supportPhone")) { company.setSupportPhone(trimOrNull(data.get("supportPhone"))); changedFields.add("supportPhone"); }
        if (data.containsKey("defaultBranch")) { company.setDefaultBranch(trimOrNull(data.get("defaultBranch"))); changedFields.add("defaultBranch"); }
        if (data.containsKey("maxUsers")) { company.setMaxUsers(parsePositiveInt(data.get("maxUsers"))); changedFields.add("maxUsers"); }
        if (data.containsKey("logo")) { company.setLogo(trimOrNull(data.get("logo"))); changedFields.add("logo"); }
        if (data.containsKey("email")) { company.setEmail(trimOrNull(data.get("email"))); changedFields.add("email"); }
        if (data.containsKey("phone")) { company.setPhone(trimOrNull(data.get("phone"))); changedFields.add("phone"); }
        if (data.containsKey("website")) { company.setWebsite(trimOrNull(data.get("website"))); changedFields.add("website"); }
        if (data.containsKey("address")) { company.setAddress(trimOrNull(data.get("address"))); changedFields.add("address"); }
        if (data.containsKey("tagline")) { company.setTagline(trimOrNull(data.get("tagline"))); changedFields.add("tagline"); }
        if (data.containsKey("copyrightText")) { company.setCopyrightText(trimOrNull(data.get("copyrightText"))); changedFields.add("copyrightText"); }
        if (data.containsKey("bankName")) { company.setBankName(trimOrNull(data.get("bankName"))); changedFields.add("bankName"); }
        if (data.containsKey("accountName")) { company.setAccountName(trimOrNull(data.get("accountName"))); changedFields.add("accountName"); }
        if (data.containsKey("accountNo")) { company.setAccountNo(trimOrNull(data.get("accountNo"))); changedFields.add("accountNo"); }
        if (data.containsKey("ifscCode")) { company.setIfscCode(trimOrNull(data.get("ifscCode"))); changedFields.add("ifscCode"); }
        if (data.containsKey("branch")) { company.setBranch(trimOrNull(data.get("branch"))); changedFields.add("branch"); }
        if (data.containsKey("policyDoc")) { company.setPolicyDoc(trimOrNull(data.get("policyDoc"))); changedFields.add("policyDoc"); }

        CompanyEntity saved = companyRepository.save(company);

        if (changedFields.size() == 1 && changedFields.contains("status") && !Objects.equals(previousStatus, saved.getStatus())) {
            logAudit(id, "STATUS_CHANGED", "Status changed from " + previousStatus + " to " + saved.getStatus());
        } else if (changedFields.size() == 1 && changedFields.contains("logo")) {
            logAudit(id, "LOGO_UPLOADED", "Updated company logo");
        } else if (changedFields.size() == 1 && changedFields.contains("policyDoc")) {
            logAudit(id, "POLICY_UPLOADED", "Updated company policy PDF");
        } else if (!changedFields.isEmpty()) {
            logAudit(id, "PROFILE_UPDATED", "Updated fields: " + String.join(", ", changedFields));
        }

        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public CompanySummaryDTO getCompanySummaries(boolean includeDeleted) {
        List<CompanyEntity> companies = includeDeleted
                ? companyRepository.findAll()
                : companyRepository.findByDeletedFalse();
        companies.sort(Comparator.comparing(CompanyEntity::getId));

        long activeCount = 0;
        long inactiveCount = 0;
        long expiringSoonCount = 0;
        long expiredCount = 0;
        long dormantCount = 0;

        List<CompanyRowDTO> rows = new ArrayList<>();
        LocalDate today = LocalDate.now();

        for (CompanyEntity c : companies) {
            Long companyId = c.getId();
            long totalEmployees = queryLong("SELECT COUNT(*) FROM employeeinfo WHERE company_id = ?", companyId);
            long activeUsers = queryLong("SELECT COUNT(*) FROM user_login WHERE company_id = ?", companyId);

            String planName = "N/A";
            String subStatus = "NO_PLAN";
            String endDateStr = null;
            long daysRemaining = 0;

            Optional<CompanySubscriptionEntity> subOpt = companySubscriptionRepository.findByCompanyId(companyId);
            if (subOpt.isPresent()) {
                CompanySubscriptionEntity sub = subOpt.get();
                planName = sub.getPlanName();
                daysRemaining = ChronoUnit.DAYS.between(today, sub.getEndDate());
                subStatus = computeDynamicSubscriptionStatus(sub.getStatus(), daysRemaining);
                endDateStr = sub.getEndDate().toString();
                if (daysRemaining < 0) daysRemaining = 0;
            }

            LocalDateTime lastLoginTime = getLastLoginTime(companyId);
            LocalDateTime lastActivityTime = getLastActivityTime(companyId, lastLoginTime);
            boolean dormant = isDormant(lastActivityTime);

            List<ChecklistItemDTO> checklist = buildSetupChecklist(c, totalEmployees, lastLoginTime != null, companyId);
            int completed = (int) checklist.stream().filter(ChecklistItemDTO::isCompleted).count();
            int total = checklist.size();
            int setupPercent = total > 0 ? Math.round((completed * 100.0f) / total) : 0;

            if (!c.isDeleted()) {
                if ("ACTIVE".equalsIgnoreCase(c.getStatus())) activeCount++;
                else inactiveCount++;
                if ("EXPIRING_SOON".equalsIgnoreCase(subStatus)) expiringSoonCount++;
                if ("EXPIRED".equalsIgnoreCase(subStatus)) expiredCount++;
                if (dormant) dormantCount++;
            }

            rows.add(CompanyRowDTO.builder()
                    .id(companyId)
                    .name(c.getName())
                    .companyCode(c.getCompanyCode())
                    .city(c.getCity())
                    .state(c.getState())
                    .status(c.getStatus())
                    .deleted(c.isDeleted())
                    .createdAt(c.getCreatedAt() != null ? c.getCreatedAt().toString().substring(0, 10) : "")
                    .totalEmployees(totalEmployees)
                    .activeUsers(activeUsers)
                    .maxUsers(c.getMaxUsers())
                    .planName(planName)
                    .subscriptionStatus(subStatus)
                    .endDate(endDateStr)
                    .daysRemaining(daysRemaining)
                    .lastLogin(lastLoginTime != null ? DTF.format(lastLoginTime) : "Never")
                    .lastActivity(lastActivityTime != null ? DTF.format(lastActivityTime) : "No activity")
                    .dormant(dormant)
                    .setupPercent(setupPercent)
                    .setupCompleted(completed)
                    .setupTotal(total)
                    .build());
        }

        return CompanySummaryDTO.builder()
                .totalCompanies(companies.size())
                .activeCompanies(activeCount)
                .inactiveCompanies(inactiveCount)
                .expiringSoonCompanies(expiringSoonCount)
                .expiredCompanies(expiredCount)
                .dormantCompanies(dormantCount)
                .companies(rows)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public CompanyDashboardDTO getCompanyDashboard(Long companyId) {
        return getCompanyDashboard(companyId, "ALL", null, null, 0, 15);
    }

    @Override
    @Transactional(readOnly = true)
    public CompanyDashboardDTO getCompanyDashboard(Long companyId, String activityType, LocalDate fromDate, LocalDate toDate, int page, int size) {
        CompanyEntity company = companyRepository.findById(companyId)
                .orElseThrow(() -> new RuntimeException("Company not found"));

        CompanyDashboardDTO dto = new CompanyDashboardDTO();
        dto.setCompany(company);
        dto.setDeleted(company.isDeleted());
        dto.setMaxUsers(company.getMaxUsers());

        // 1. Admins (company-filtered query instead of findAll())
        List<AdminUserDTO> admins = loadCompanyAdmins(companyId);
        dto.setAdmins(admins);
        if (!admins.isEmpty()) {
            dto.setPrimaryAdmin(admins.get(0));
        }

        // 2. Core & business metrics (explicit company_id SQL queries — safe from Hibernate session @TenantId)
        LocalDate today = LocalDate.now();
        LocalDateTime startOfMonth = today.withDayOfMonth(1).atStartOfDay();
        Timestamp monthTs = Timestamp.valueOf(startOfMonth);

        long totalEmployees = queryLong("SELECT COUNT(*) FROM employeeinfo WHERE company_id = ?", companyId);
        long activeEmployees = queryLong("SELECT COUNT(*) FROM employeeinfo WHERE company_id = ? AND (empStatus IS NULL OR empStatus = 1)", companyId);
        long inactiveEmployees = Math.max(0, totalEmployees - activeEmployees);
        long activeUsers = queryLong("SELECT COUNT(*) FROM user_login WHERE company_id = ?", companyId);
        long attendanceToday = queryLong("SELECT COUNT(DISTINCT employee_id) FROM employee_attendance WHERE company_id = ? AND attendance_date = ?", companyId, java.sql.Date.valueOf(today));

        long solarSites = queryLong("SELECT COUNT(*) FROM site_details WHERE company_id = ?", companyId);
        Map<String, Long> siteBreakdown = new LinkedHashMap<>();
        try {
            List<Map<String, Object>> statusRows = jdbcTemplate.queryForList(
                    "SELECT COALESCE(NULLIF(TRIM(site_status), ''), 'Unspecified') AS st, COUNT(*) AS cnt " +
                            "FROM site_details WHERE company_id = ? GROUP BY st ORDER BY cnt DESC",
                    companyId
            );
            for (Map<String, Object> r : statusRows) {
                siteBreakdown.put(String.valueOf(r.get("st")), ((Number) r.get("cnt")).longValue());
            }
        } catch (Exception ignored) {}

        long inquiries = queryLong("SELECT COUNT(*) FROM inquiry WHERE company_id = ?", companyId);
        long inquiriesThisMonth = queryLong("SELECT COUNT(*) FROM inquiry WHERE company_id = ? AND created_at >= ?", companyId, monthTs);

        long quotations = queryLong("SELECT COUNT(*) FROM quotation_logs WHERE company_id = ?", companyId);
        long quotationsThisMonth = queryLong("SELECT COUNT(*) FROM quotation_logs WHERE company_id = ? AND created_date >= ?", companyId, monthTs);
        BigDecimal quotationsAmountThisMonth = queryBigDecimal(
                "SELECT COALESCE(SUM(effective_price), 0) FROM quotation_logs WHERE company_id = ? AND created_date >= ?",
                companyId, monthTs
        );

        long expenses = queryLong("SELECT COUNT(*) FROM expenses WHERE company_id = ?", companyId);
        long expensesThisMonth = queryLong("SELECT COUNT(*) FROM expenses WHERE company_id = ? AND created_at >= ?", companyId, monthTs);
        BigDecimal expensesAmountThisMonth = queryBigDecimal(
                "SELECT COALESCE(SUM(total_amount), 0) FROM expenses WHERE company_id = ? AND created_at >= ?",
                companyId, monthTs
        );

        long pendingLeaves = queryLong("SELECT COUNT(*) FROM employee_leave WHERE company_id = ? AND UPPER(status) = 'PENDING'", companyId);
        long pendingManualTimesheets = queryLong("SELECT COUNT(*) FROM manual_timesheet_requests WHERE company_id = ? AND UPPER(status) = 'PENDING'", companyId);

        dto.setTotalEmployees(totalEmployees);
        dto.setActiveEmployees(activeEmployees);
        dto.setInactiveEmployees(inactiveEmployees);
        dto.setActiveUsers(activeUsers);
        dto.setAttendanceToday(attendanceToday);
        dto.setSolarSites(solarSites);
        dto.setSiteStatusBreakdown(siteBreakdown);
        dto.setInquiries(inquiries);
        dto.setInquiriesThisMonth(inquiriesThisMonth);
        dto.setQuotations(quotations);
        dto.setQuotationsThisMonth(quotationsThisMonth);
        dto.setQuotationsAmountThisMonth(quotationsAmountThisMonth);
        dto.setExpenses(expenses);
        dto.setExpensesThisMonth(expensesThisMonth);
        dto.setExpensesAmountThisMonth(expensesAmountThisMonth);
        dto.setPendingLeaves(pendingLeaves);
        dto.setPendingManualTimesheets(pendingManualTimesheets);

        // 3. Last Login & Dormancy
        LocalDateTime lastLoginTime = getLastLoginTime(companyId);
        dto.setLastLogin(lastLoginTime != null ? DTF.format(lastLoginTime) : "Never");

        // 4. Recent Activities (multi-module, filterable & paginated)
        List<ActivityDTO> allActivities = collectRecentActivities(company, companyId);
        LocalDateTime latestActivityTime = null;
        if (!allActivities.isEmpty()) {
            allActivities.sort((a, b) -> b.getTimestamp().compareTo(a.getTimestamp()));
            dto.setLastActivity(allActivities.get(0).getTimestamp());
            try {
                latestActivityTime = LocalDateTime.parse(allActivities.get(0).getTimestamp(), DTF);
            } catch (Exception ignored) {}
        } else {
            dto.setLastActivity("No recent activity");
        }
        if (latestActivityTime == null) {
            latestActivityTime = lastLoginTime;
        }
        dto.setDormant(isDormant(latestActivityTime));
        dto.setDaysSinceLastActivity(latestActivityTime != null
                ? Math.max(0, ChronoUnit.DAYS.between(latestActivityTime.toLocalDate(), today))
                : -1);

        String typeFilter = (activityType != null && !activityType.trim().isEmpty()) ? activityType.trim().toUpperCase() : "ALL";
        List<ActivityDTO> filtered = allActivities.stream()
                .filter(a -> "ALL".equals(typeFilter) || typeFilter.equalsIgnoreCase(a.getType()))
                .filter(a -> {
                    if (fromDate == null && toDate == null) return true;
                    try {
                        LocalDate actDate = LocalDate.parse(a.getTimestamp().substring(0, 10));
                        if (fromDate != null && actDate.isBefore(fromDate)) return false;
                        if (toDate != null && actDate.isAfter(toDate)) return false;
                        return true;
                    } catch (Exception ex) {
                        return false;
                    }
                })
                .collect(Collectors.toList());

        int safeSize = Math.max(5, Math.min(size, 50));
        int safePage = Math.max(0, page);
        int totalFiltered = filtered.size();
        int totalPages = totalFiltered == 0 ? 1 : (int) Math.ceil((double) totalFiltered / safeSize);
        if (safePage >= totalPages) safePage = Math.max(0, totalPages - 1);
        int fromIdx = Math.min(safePage * safeSize, totalFiltered);
        int toIdx = Math.min(fromIdx + safeSize, totalFiltered);

        dto.setRecentActivities(filtered.subList(fromIdx, toIdx));
        dto.setActivityPage(safePage);
        dto.setActivitySize(safeSize);
        dto.setActivityTotal(totalFiltered);
        dto.setActivityTotalPages(totalPages);

        // 5. Setup Checklist
        List<ChecklistItemDTO> checklist = buildSetupChecklist(company, totalEmployees, lastLoginTime != null, companyId);
        int completedCount = (int) checklist.stream().filter(ChecklistItemDTO::isCompleted).count();
        dto.setSetupChecklist(checklist);
        dto.setSetupCompletedCount(completedCount);
        dto.setSetupTotalCount(checklist.size());
        dto.setSetupPercent(checklist.isEmpty() ? 0 : Math.round((completedCount * 100.0f) / checklist.size()));

        // 6. Subscription & History
        companySubscriptionRepository.findByCompanyId(companyId).ifPresent(sub -> {
            SubscriptionDTO subDto = new SubscriptionDTO();
            subDto.setId(sub.getId());
            subDto.setPlanName(sub.getPlanName());
            long days = ChronoUnit.DAYS.between(today, sub.getEndDate());
            String dynamicStatus = computeDynamicSubscriptionStatus(sub.getStatus(), days);
            subDto.setStatus(dynamicStatus);
            subDto.setStartDate(sub.getStartDate().toString());
            subDto.setEndDate(sub.getEndDate().toString());
            subDto.setDaysRemaining(days < 0 ? 0 : days);
            subDto.setAmount(sub.getAmount());
            subDto.setPaymentStatus(sub.getPaymentStatus());
            subDto.setPaymentNotes(sub.getPaymentNotes());
            dto.setSubscription(subDto);
        });

        List<SubscriptionHistoryDTO> subHistory = subscriptionHistoryRepository
                .findTop20ByCompanyIdOrderByCreatedAtDesc(companyId).stream()
                .map(h -> SubscriptionHistoryDTO.builder()
                        .id(h.getId())
                        .planName(h.getPlanName())
                        .status(h.getStatus())
                        .previousEndDate(h.getPreviousEndDate() != null ? h.getPreviousEndDate().toString() : null)
                        .newEndDate(h.getNewEndDate() != null ? h.getNewEndDate().toString() : null)
                        .amount(h.getAmount())
                        .paymentStatus(h.getPaymentStatus())
                        .paymentMode(h.getPaymentMode())
                        .notes(h.getNotes())
                        .changedBy(h.getChangedBy())
                        .createdAt(h.getCreatedAt() != null ? DTF.format(h.getCreatedAt()) : "")
                        .build())
                .collect(Collectors.toList());
        dto.setSubscriptionHistory(subHistory);

        // 7. Modules
        List<ModuleDTO> moduleDTOs = companyModuleService.getAllModules(companyId).stream()
                .map(m -> {
                    ModuleDTO mdto = new ModuleDTO();
                    mdto.setCode(m.getModuleCode());
                    mdto.setEnabled(m.isEnabled());
                    return mdto;
                })
                .collect(Collectors.toList());
        dto.setModules(moduleDTOs);

        // 8. SuperAdmin Audit Logs
        List<AuditLogDTO> auditLogs = auditLogRepository
                .findTop30ByCompanyIdOrderByCreatedAtDesc(companyId).stream()
                .map(a -> AuditLogDTO.builder()
                        .id(a.getId())
                        .action(a.getAction())
                        .summary(a.getSummary())
                        .performedBy(a.getPerformedBy())
                        .createdAt(a.getCreatedAt() != null ? DTF.format(a.getCreatedAt()) : "")
                        .build())
                .collect(Collectors.toList());
        dto.setAuditLogs(auditLogs);

        return dto;
    }

    @Override
    @Transactional
    public void updateSubscription(Long companyId, String planExtension, String customEndDate, String status) {
        Map<String, String> data = new HashMap<>();
        if (planExtension != null) data.put("planExtension", planExtension);
        if (customEndDate != null) data.put("customEndDate", customEndDate);
        if (status != null) data.put("status", status);
        updateSubscription(companyId, data);
    }

    @Override
    @Transactional
    public void updateSubscription(Long companyId, Map<String, String> data) {
        CompanySubscriptionEntity sub = companySubscriptionRepository.findByCompanyId(companyId)
                .orElseThrow(() -> new RuntimeException("Subscription not found"));

        String planExtension = trimOrNull(data.get("planExtension"));
        String customEndDate = trimOrNull(data.get("customEndDate"));
        String status = trimOrNull(data.get("status"));
        BigDecimal amount = parseBigDecimal(data.get("amount"));
        String paymentStatus = trimOrNull(data.get("paymentStatus"));
        String paymentMode = trimOrNull(data.get("paymentMode"));
        String notes = trimOrNull(data.get("notes"));

        LocalDate previousEnd = sub.getEndDate();
        if (status != null) {
            sub.setStatus(status);
        }

        LocalDate newEnd = previousEnd;
        if (newEnd.isBefore(LocalDate.now())) {
            newEnd = LocalDate.now();
        }

        if (planExtension != null && !"NONE".equalsIgnoreCase(planExtension)) {
            newEnd = calculateEndDate(newEnd, planExtension, customEndDate);
            sub.setPlanName(planExtension);
            sub.setEndDate(newEnd);
            sub.setStatus("ACTIVE");
        }

        if (amount != null) {
            sub.setAmount(amount);
        }
        if (paymentStatus != null) {
            sub.setPaymentStatus(paymentStatus);
        }
        if (notes != null) {
            sub.setPaymentNotes(notes);
        }

        companySubscriptionRepository.save(sub);

        recordSubscriptionHistory(companyId, sub.getPlanName(), sub.getStatus(),
                previousEnd, sub.getEndDate(), amount,
                paymentStatus != null ? paymentStatus : sub.getPaymentStatus(),
                paymentMode, notes);

        logAudit(companyId, "SUBSCRIPTION_UPDATED",
                "Plan: " + sub.getPlanName() + ", Status: " + sub.getStatus() +
                        ", End: " + previousEnd + " -> " + sub.getEndDate() +
                        (amount != null ? ", Amount: ₹" + amount : "") +
                        (notes != null ? " (" + notes + ")" : ""));
    }

    @Override
    @Transactional
    public void resetAdminPassword(Long companyId, Long adminUserId, String newPassword) {
        if (newPassword == null || newPassword.trim().length() < 6) {
            throw new RuntimeException("New password must be at least 6 characters long.");
        }
        LoginEntity adminLogin = loginRepository.findById(adminUserId)
                .orElseThrow(() -> new RuntimeException("Admin user not found."));
        if (adminLogin.getCompanyId() == null || !adminLogin.getCompanyId().equals(companyId)) {
            throw new RuntimeException("Admin user does not belong to this company.");
        }
        adminLogin.setPassword(passwordEncoder.encode(newPassword.trim()));
        loginRepository.save(adminLogin);
        logAudit(companyId, "ADMIN_PASSWORD_RESET", "Reset password for admin user: " + adminLogin.getUsername());
    }

    @Override
    @Transactional
    public void logAudit(Long companyId, String action, String summary) {
        if (companyId == null) return;
        CompanyAuditLogEntity log = CompanyAuditLogEntity.builder()
                .companyId(companyId)
                .action(action)
                .summary(summary)
                .performedBy(getCurrentActor())
                .createdAt(LocalDateTime.now())
                .build();
        auditLogRepository.save(log);
    }

    @Override
    @Transactional
    public void softDeleteCompany(Long companyId) {
        CompanyEntity company = companyRepository.findById(companyId)
                .orElseThrow(() -> new RuntimeException("Company not found"));
        company.setDeleted(true);
        company.setDeletedAt(LocalDateTime.now());
        companyRepository.save(company);
        logAudit(companyId, "COMPANY_DELETED", "Soft-deleted company '" + company.getName() + "'");
    }

    @Override
    @Transactional
    public void restoreCompany(Long companyId) {
        CompanyEntity company = companyRepository.findById(companyId)
                .orElseThrow(() -> new RuntimeException("Company not found"));
        company.setDeleted(false);
        company.setDeletedAt(null);
        companyRepository.save(company);
        logAudit(companyId, "COMPANY_RESTORED", "Restored company '" + company.getName() + "'");
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private List<AdminUserDTO> loadCompanyAdmins(Long companyId) {
        List<AdminUserDTO> admins = new ArrayList<>();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT ul.id, ul.username, ul.login_time, r.role_id, " +
                        "e.id AS emp_id, e.firstName, e.lastName, e.phoneno " +
                        "FROM user_login ul " +
                        "INNER JOIN user_roles ur ON ur.user_id = ul.id " +
                        "INNER JOIN roles r ON r.id = ur.role_id " +
                        "LEFT JOIN employeeinfo e ON e.company_id = ul.company_id AND LOWER(e.email) = LOWER(ul.username) " +
                        "WHERE ul.company_id = ? AND r.role_id = 'ADMIN' " +
                        "ORDER BY ul.id ASC",
                companyId
        );
        for (Map<String, Object> r : rows) {
            String first = r.get("firstName") != null ? String.valueOf(r.get("firstName")).trim() : "";
            String last = r.get("lastName") != null ? String.valueOf(r.get("lastName")).trim() : "";
            String fullName = (first + " " + last).trim();
            Timestamp loginTs = r.get("login_time") instanceof Timestamp ? (Timestamp) r.get("login_time") : null;
            admins.add(AdminUserDTO.builder()
                    .id(((Number) r.get("id")).longValue())
                    .employeeId(r.get("emp_id") != null ? ((Number) r.get("emp_id")).longValue() : null)
                    .fullName(fullName.isEmpty() ? null : fullName)
                    .phone(r.get("phoneno") != null ? String.valueOf(r.get("phoneno")) : null)
                    .username(String.valueOf(r.get("username")))
                    .role(String.valueOf(r.get("role_id")))
                    .loginTime(loginTs != null ? DTF.format(loginTs.toLocalDateTime()) : null)
                    .build());
        }
        return admins;
    }

    private List<ActivityDTO> collectRecentActivities(CompanyEntity company, Long companyId) {
        List<ActivityDTO> activities = new ArrayList<>();

        // Logins
        for (Map<String, Object> r : jdbcTemplate.queryForList(
                "SELECT username, login_time FROM user_login WHERE company_id = ? AND login_time IS NOT NULL ORDER BY login_time DESC LIMIT 20",
                companyId)) {
            LocalDateTime t = ((Timestamp) r.get("login_time")).toLocalDateTime();
            activities.add(ActivityDTO.builder()
                    .description("User logged in: " + r.get("username"))
                    .type("LOGIN")
                    .timestamp(DTF.format(t))
                    .icon("fas fa-sign-in-alt")
                    .badgeClass("bg-primary")
                    .build());
        }

        // Employees
        for (Map<String, Object> r : jdbcTemplate.queryForList(
                "SELECT firstName, lastName, email, auditTimeStamp FROM employeeinfo WHERE company_id = ? ORDER BY id DESC LIMIT 20",
                companyId)) {
            Timestamp ts = r.get("auditTimeStamp") instanceof Timestamp ? (Timestamp) r.get("auditTimeStamp") : null;
            LocalDateTime t = ts != null ? ts.toLocalDateTime() : (company.getCreatedAt() != null ? company.getCreatedAt() : LocalDateTime.now());
            String name = ((r.get("firstName") != null ? r.get("firstName") : "") + " " + (r.get("lastName") != null ? r.get("lastName") : "")).trim();
            activities.add(ActivityDTO.builder()
                    .description("Employee: " + (name.isEmpty() ? "-" : name) + (r.get("email") != null ? " (" + r.get("email") + ")" : ""))
                    .type("EMPLOYEE")
                    .timestamp(DTF.format(t))
                    .icon("fas fa-user-check")
                    .badgeClass("bg-info text-dark")
                    .build());
        }

        // Solar Sites
        for (Map<String, Object> r : jdbcTemplate.queryForList(
                "SELECT customer_name, site_status, created_at FROM site_details WHERE company_id = ? ORDER BY created_at DESC LIMIT 20",
                companyId)) {
            Timestamp ts = r.get("created_at") instanceof Timestamp ? (Timestamp) r.get("created_at") : null;
            LocalDateTime t = ts != null ? ts.toLocalDateTime() : LocalDateTime.now();
            activities.add(ActivityDTO.builder()
                    .description("Solar Site created: " + r.get("customer_name") + " (" + r.get("site_status") + ")")
                    .type("SOLAR_SITE")
                    .timestamp(DTF.format(t))
                    .icon("fas fa-solar-panel")
                    .badgeClass("bg-warning text-dark")
                    .build());
        }

        // Inquiries
        for (Map<String, Object> r : jdbcTemplate.queryForList(
                "SELECT name, status, created_at FROM inquiry WHERE company_id = ? ORDER BY created_at DESC LIMIT 20",
                companyId)) {
            Timestamp ts = r.get("created_at") instanceof Timestamp ? (Timestamp) r.get("created_at") : null;
            LocalDateTime t = ts != null ? ts.toLocalDateTime() : LocalDateTime.now();
            activities.add(ActivityDTO.builder()
                    .description("Inquiry: " + (r.get("name") != null ? r.get("name") : "Customer") + (r.get("status") != null ? " [" + r.get("status") + "]" : ""))
                    .type("INQUIRY")
                    .timestamp(DTF.format(t))
                    .icon("fas fa-headset")
                    .badgeClass("bg-primary")
                    .build());
        }

        // Quotations
        for (Map<String, Object> r : jdbcTemplate.queryForList(
                "SELECT quotation_no, customer_name, effective_price, created_date FROM quotation_logs WHERE company_id = ? ORDER BY created_date DESC LIMIT 20",
                companyId)) {
            Timestamp ts = r.get("created_date") instanceof Timestamp ? (Timestamp) r.get("created_date") : null;
            LocalDateTime t = ts != null ? ts.toLocalDateTime() : LocalDateTime.now();
            activities.add(ActivityDTO.builder()
                    .description("Quotation #" + r.get("quotation_no") + " for " + r.get("customer_name") +
                            (r.get("effective_price") != null ? " (₹" + r.get("effective_price") + ")" : ""))
                    .type("QUOTATION")
                    .timestamp(DTF.format(t))
                    .icon("fas fa-file-invoice-dollar")
                    .badgeClass("bg-success")
                    .build());
        }

        // Expenses
        for (Map<String, Object> r : jdbcTemplate.queryForList(
                "SELECT expense_type, total_amount, created_at FROM expenses WHERE company_id = ? ORDER BY created_at DESC LIMIT 20",
                companyId)) {
            Timestamp ts = r.get("created_at") instanceof Timestamp ? (Timestamp) r.get("created_at") : null;
            LocalDateTime t = ts != null ? ts.toLocalDateTime() : LocalDateTime.now();
            activities.add(ActivityDTO.builder()
                    .description("Expense submitted: " + r.get("expense_type") + " (₹" + r.get("total_amount") + ")")
                    .type("EXPENSE")
                    .timestamp(DTF.format(t))
                    .icon("fas fa-receipt")
                    .badgeClass("bg-secondary")
                    .build());
        }

        // Leaves
        for (Map<String, Object> r : jdbcTemplate.queryForList(
                "SELECT leave_description, status, created_at FROM employee_leave WHERE company_id = ? ORDER BY created_at DESC LIMIT 20",
                companyId)) {
            Timestamp ts = r.get("created_at") instanceof Timestamp ? (Timestamp) r.get("created_at") : null;
            LocalDateTime t = ts != null ? ts.toLocalDateTime() : LocalDateTime.now();
            String status = r.get("status") != null ? String.valueOf(r.get("status")) : "";
            String action = "Approved".equalsIgnoreCase(status) ? "Leave approved" : "Leave requested";
            activities.add(ActivityDTO.builder()
                    .description(action + ": " + (r.get("leave_description") != null ? r.get("leave_description") : "Employee Leave") + " [" + status + "]")
                    .type("LEAVE")
                    .timestamp(DTF.format(t))
                    .icon("fas fa-calendar-check")
                    .badgeClass("bg-danger")
                    .build());
        }

        // SuperAdmin Audit Logs
        for (CompanyAuditLogEntity a : auditLogRepository.findTop30ByCompanyIdOrderByCreatedAtDesc(companyId)) {
            LocalDateTime t = a.getCreatedAt() != null ? a.getCreatedAt() : LocalDateTime.now();
            activities.add(ActivityDTO.builder()
                    .description("[" + a.getAction() + "] " + a.getSummary() + " (by " + (a.getPerformedBy() != null ? a.getPerformedBy() : "system") + ")")
                    .type("ADMIN_AUDIT")
                    .timestamp(DTF.format(t))
                    .icon("fas fa-shield-alt")
                    .badgeClass("bg-dark")
                    .build());
        }

        if (company.getUpdatedAt() != null && activities.stream().noneMatch(a -> "ADMIN_AUDIT".equals(a.getType()))) {
            activities.add(ActivityDTO.builder()
                    .description("Company configuration updated")
                    .type("CONFIG")
                    .timestamp(DTF.format(company.getUpdatedAt()))
                    .icon("fas fa-cog")
                    .badgeClass("bg-dark")
                    .build());
        }

        return activities;
    }

    private List<ChecklistItemDTO> buildSetupChecklist(CompanyEntity c, long totalEmployees, boolean adminLoggedIn, Long companyId) {
        List<ChecklistItemDTO> items = new ArrayList<>();
        long designationCount = queryLong("SELECT COUNT(*) FROM designation WHERE company_id = ?", companyId);
        long branchCount = queryLong("SELECT COUNT(*) FROM branchmaster WHERE company_id = ?", companyId);
        long holidayCount = queryLong("SELECT COUNT(*) FROM holidays WHERE company_id = ? AND year = ?", companyId, LocalDate.now().getYear());

        items.add(ChecklistItemDTO.builder()
                .key("LOGO").label("Company Logo")
                .completed(notBlank(c.getLogo()))
                .detail(notBlank(c.getLogo()) ? "Uploaded" : "Missing").build());
        items.add(ChecklistItemDTO.builder()
                .key("CONTACT").label("Official Contact & Address")
                .completed(notBlank(c.getPhone()) && notBlank(c.getEmail()) && notBlank(c.getAddress()))
                .detail(notBlank(c.getPhone()) && notBlank(c.getEmail()) && notBlank(c.getAddress()) ? "Complete" : "Incomplete").build());
        items.add(ChecklistItemDTO.builder()
                .key("BANK").label("Bank Details (Quotation PDF)")
                .completed(notBlank(c.getBankName()) && notBlank(c.getAccountNo()) && notBlank(c.getIfscCode()))
                .detail(notBlank(c.getBankName()) && notBlank(c.getAccountNo()) && notBlank(c.getIfscCode()) ? "Configured" : "Not configured").build());
        items.add(ChecklistItemDTO.builder()
                .key("POLICY").label("Custom Policy PDF")
                .completed(notBlank(c.getPolicyDoc()))
                .detail(notBlank(c.getPolicyDoc()) ? "Uploaded" : "Using default PDF").build());
        items.add(ChecklistItemDTO.builder()
                .key("DESIGNATIONS").label("Positions (Designations)")
                .completed(designationCount > 0)
                .detail(designationCount + " configured").build());
        items.add(ChecklistItemDTO.builder()
                .key("BRANCHES").label("Branches")
                .completed(branchCount > 0)
                .detail(branchCount + " configured").build());
        items.add(ChecklistItemDTO.builder()
                .key("HOLIDAYS").label("Holiday Calendar (" + LocalDate.now().getYear() + ")")
                .completed(holidayCount > 0)
                .detail(holidayCount + " holidays").build());
        items.add(ChecklistItemDTO.builder()
                .key("ADMIN_LOGIN").label("Root Admin First Login")
                .completed(adminLoggedIn)
                .detail(adminLoggedIn ? "Logged in" : "Pending").build());
        items.add(ChecklistItemDTO.builder()
                .key("TEAM").label("Team Members Added")
                .completed(totalEmployees > 1)
                .detail(Math.max(0, totalEmployees - 1) + " team member(s)").build());
        return items;
    }

    private void recordSubscriptionHistory(Long companyId, String planName, String status,
                                           LocalDate previousEnd, LocalDate newEnd,
                                           BigDecimal amount, String paymentStatus,
                                           String paymentMode, String notes) {
        CompanySubscriptionHistoryEntity history = CompanySubscriptionHistoryEntity.builder()
                .companyId(companyId)
                .planName(planName)
                .status(status)
                .previousEndDate(previousEnd)
                .newEndDate(newEnd)
                .amount(amount)
                .paymentStatus(paymentStatus)
                .paymentMode(paymentMode)
                .notes(notes)
                .changedBy(getCurrentActor())
                .createdAt(LocalDateTime.now())
                .build();
        subscriptionHistoryRepository.save(history);
    }

    private LocalDate calculateEndDate(LocalDate baseDate, String plan, String customEndDate) {
        switch (plan) {
            case "Trial 14 Days": return baseDate.plusDays(14);
            case "Trial 30 Days": return baseDate.plusDays(30);
            case "1 Month": return baseDate.plusMonths(1);
            case "3 Months": return baseDate.plusMonths(3);
            case "6 Months": return baseDate.plusMonths(6);
            case "1 Year": return baseDate.plusYears(1);
            case "2 Years": return baseDate.plusYears(2);
            case "Custom":
                if (customEndDate != null) {
                    return LocalDate.parse(customEndDate);
                }
                return baseDate.plusYears(1);
            default:
                return baseDate.plusYears(1);
        }
    }

    private String computeDynamicSubscriptionStatus(String currentStatus, long daysRemaining) {
        if ("ACTIVE".equalsIgnoreCase(currentStatus)) {
            if (daysRemaining < 0) return "EXPIRED";
            if (daysRemaining <= 30) return "EXPIRING_SOON";
        }
        return currentStatus;
    }

    private LocalDateTime getLastLoginTime(Long companyId) {
        try {
            List<Timestamp> list = jdbcTemplate.queryForList(
                    "SELECT MAX(login_time) FROM user_login WHERE company_id = ?",
                    Timestamp.class,
                    companyId
            );
            return (!list.isEmpty() && list.get(0) != null) ? list.get(0).toLocalDateTime() : null;
        } catch (Exception ex) {
            return null;
        }
    }

    private LocalDateTime getLastActivityTime(Long companyId, LocalDateTime lastLogin) {
        LocalDateTime latest = lastLogin;
        String[] queries = {
                "SELECT MAX(created_at) FROM site_details WHERE company_id = ?",
                "SELECT MAX(created_date) FROM quotation_logs WHERE company_id = ?",
                "SELECT MAX(created_at) FROM expenses WHERE company_id = ?",
                "SELECT MAX(created_at) FROM inquiry WHERE company_id = ?",
                "SELECT MAX(created_at) FROM employee_leave WHERE company_id = ?"
        };
        for (String q : queries) {
            try {
                List<Timestamp> res = jdbcTemplate.queryForList(q, Timestamp.class, companyId);
                if (!res.isEmpty() && res.get(0) != null) {
                    LocalDateTime t = res.get(0).toLocalDateTime();
                    if (latest == null || t.isAfter(latest)) {
                        latest = t;
                    }
                }
            } catch (Exception ignored) {}
        }
        return latest;
    }

    private boolean isDormant(LocalDateTime lastActivity) {
        if (lastActivity == null) return true;
        return ChronoUnit.DAYS.between(lastActivity.toLocalDate(), LocalDate.now()) >= DORMANT_DAYS_THRESHOLD;
    }

    private long queryLong(String sql, Object... args) {
        try {
            Long val = jdbcTemplate.queryForObject(sql, Long.class, args);
            return val != null ? val : 0L;
        } catch (Exception ex) {
            return 0L;
        }
    }

    private BigDecimal queryBigDecimal(String sql, Object... args) {
        try {
            BigDecimal val = jdbcTemplate.queryForObject(sql, BigDecimal.class, args);
            return val != null ? val : BigDecimal.ZERO;
        } catch (Exception ex) {
            return BigDecimal.ZERO;
        }
    }

    private String resolveCompanyCode(String requestedCode, String companyName) {
        String cleaned = trimOrNull(requestedCode);
        if (cleaned != null) {
            cleaned = cleaned.replaceAll("[^a-zA-Z0-9]", "").toUpperCase();
            if (!cleaned.isEmpty()) {
                return cleaned.length() > 10 ? cleaned.substring(0, 10) : cleaned;
            }
        }
        if (companyName != null && !companyName.trim().isEmpty()) {
            String[] parts = companyName.trim().split("\\s+");
            if (parts.length >= 2) {
                StringBuilder sb = new StringBuilder();
                for (String p : parts) {
                    if (!p.isEmpty() && Character.isLetterOrDigit(p.charAt(0))) {
                        sb.append(Character.toUpperCase(p.charAt(0)));
                    }
                    if (sb.length() >= 4) break;
                }
                if (sb.length() >= 2) return sb.toString();
            }
            String alpha = companyName.replaceAll("[^a-zA-Z0-9]", "").toUpperCase();
            if (!alpha.isEmpty()) {
                return alpha.length() > 4 ? alpha.substring(0, 4) : alpha;
            }
        }
        return "CMP";
    }

    private String getCurrentActor() {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
                return auth.getName();
            }
        } catch (Exception ignored) {}
        return "system";
    }

    private String trimOrNull(String val) {
        if (val == null) return null;
        String t = val.trim();
        return t.isEmpty() ? null : t;
    }

    private boolean notBlank(String val) {
        return val != null && !val.trim().isEmpty();
    }

    private Integer parsePositiveInt(String val) {
        if (val == null || val.trim().isEmpty()) return null;
        try {
            int parsed = Integer.parseInt(val.trim());
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private BigDecimal parseBigDecimal(String val) {
        if (val == null || val.trim().isEmpty()) return null;
        try {
            return new BigDecimal(val.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private boolean parseBooleanDefaultTrue(String val) {
        if (val == null || val.trim().isEmpty()) return true;
        return !"false".equalsIgnoreCase(val.trim()) && !"0".equals(val.trim());
    }
}
