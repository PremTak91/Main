package com.web.nrs.service;

import com.web.nrs.dto.EmployeeDTO;
import com.web.nrs.dto.EmployeeListDTO;
import com.web.nrs.dto.TimesheetDTO;
import com.web.nrs.entity.DesignationEntity;
import com.web.nrs.entity.EmployeeEntity;
import com.web.nrs.entity.RoleEntity;
import com.web.nrs.model.EmployeeRegistrationRequest;
import org.springframework.web.multipart.MultipartFile;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface EmployeeService {
    Page<EmployeeListDTO> getAllEmployees(Pageable pageable);
    public boolean save(EmployeeRegistrationRequest employeeRegistrationRequest);

    List<RoleEntity> getAllRoles();

    List<DesignationEntity> getAllDesignation();
    void ensureDefaultDesignations(Long companyId);
    void ensureDefaultHolidays(Long companyId);
    void ensureDefaultBranch(Long companyId, String branchName);
    java.util.List<java.util.Map<String, Object>> getBranchesForCurrentCompany();
    Long ensureRootAdminEmployee(Long companyId);
    Long ensureRootAdminEmployee(Long companyId, String adminFirstName, String adminLastName, String adminPhone);
    Optional<EmployeeEntity> getEmployeeByEmailId(String emailId);

    EmployeeDTO getProfileDetailsByEmailId(String emailId);

    boolean updateEmployee(EmployeeEntity employee, EmployeeRegistrationRequest employeeDetails, MultipartFile photo);

    void uploadProfilePhoto(Long employeeId, MultipartFile photo);

    Optional<EmployeeEntity> findEmployeeById(long id);

    String punchIn(Long employeeId);
    String punchOut(Long employeeId);
    String getAttendanceStatus(Long employeeId);

    // Employee edit and delete
    EmployeeEntity getEmployeeDetailsById(Long id);
    boolean updateEmployeeById(Long id, EmployeeRegistrationRequest request);
    boolean softDeleteEmployee(Long id);
    boolean hardDeleteEmployee(Long id);

    // Timesheet
    Page<TimesheetDTO> getTimesheetRecords(Long employeeId, String employeeName, LocalDate startDate, LocalDate endDate, Pageable pageable);
    String calculateTotalWorkingHours(Long employeeId, String employeeName, LocalDate startDate, LocalDate endDate);
    boolean editTimesheetRecord(Long timesheetId, LocalDateTime inTime, LocalDateTime outTime);
    boolean deleteTimesheetRecord(Long timesheetId);

    List<EmployeeEntity> getDealerEmployees();

    List<EmployeeEntity> getActiveApprovers();
    void createManualTimesheetRequest(Long employeeId, LocalDate date, LocalDateTime inTime, LocalDateTime outTime, String reason, Long approverId);
    List<java.util.Map<String, Object>> getManualRequestsForEmployee(Long employeeId);
    List<java.util.Map<String, Object>> getPendingManualRequestsForApprover(Long approverId, boolean isSuperAdmin);
    void approveManualTimesheetRequest(Long requestId, String approverEmail);
    void rejectManualTimesheetRequest(Long requestId, String reason, String approverEmail);
    void deleteManualTimesheetRequest(Long requestId);
    List<java.util.Map<String, Object>> getAllManualRequests();
    List<java.util.Map<String, Object>> getEmployeeIdAndNames();
    org.springframework.data.domain.Page<com.web.nrs.dto.MissingTimesheetDTO> getMissingTimesheets(
            Long employeeId, String employeeName, LocalDate startDate, LocalDate endDate, org.springframework.data.domain.Pageable pageable);
}
