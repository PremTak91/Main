package com.web.nrs.service.impl;

import com.web.nrs.dto.EmployeeDTO;
import com.web.nrs.dto.EmployeeListDTO;
import com.web.nrs.dto.TimesheetDTO;
import com.web.nrs.entity.*;
import com.web.nrs.model.EmployeeRegistrationRequest;
import com.web.nrs.repository.*;
import com.web.nrs.service.EmployeeService;
import com.web.nrs.utils.ConstantUtils;
import com.web.nrs.utils.ValidationUtils;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@AllArgsConstructor
public class EmployeeServiceImpl implements EmployeeService {
    private final PasswordEncoder passwordEncoder;
    private final EmployeeRepository employeeRepository;
    private final LoginRepository loginRepository;
    private final RoleRepository roleRepository;
    private final UserRoleRepository userRoleRepository;
    private final DesignationRepository designationRepository;
    private final EmployeeAttendanceRepository employeeAttendanceRepository;
    private final EmployeeMainterRepository employeeMainterRepository;
    private final com.web.nrs.service.CloudinaryStorageService cloudinaryStorageService;
    private final ManualTimesheetRequestRepository manualTimesheetRequestRepository;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;
    private final org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Override
    public Page<EmployeeListDTO> getAllEmployees(Pageable pageable) {
        Page<EmployeeEntity> employeePage = employeeRepository.findAll(pageable);
        
        return employeePage.map(employee -> {
            // Merge firstName and lastName for name column
            String employeeName = Stream.of(employee.getFirstName(), employee.getLastName())
                    .filter(s -> s != null && !s.isBlank())
                    .collect(Collectors.joining(" "));
            
            // Get designation name
            String designationName = "";
            if (employee.getDesignationId() != null) {
                designationName = designationRepository.findById(employee.getDesignationId())
                        .map(DesignationEntity::getDesignation)
                        .orElse("");
            }
            
            // Get maintainer name (if empMainterId is set)
            String maintainerName = "";
            if (employee.getEmpMainterId() != null) {
                maintainerName = employeeRepository.findById(employee.getEmpMainterId())
                        .map(e -> Stream.of(e.getFirstName(), e.getLastName())
                                .filter(s -> s != null && !s.isBlank())
                                .collect(Collectors.joining(" ")))
                        .orElse("");
            }
            
            // Map employee status (handle null)
            Integer empStatus = employee.getEmpStatus();
            String status;
            if (empStatus == null) {
                status = "Unknown";
            } else {
                status = switch (empStatus) {
                    case 1 -> "Active";
                    case 2 -> "Inactive";
                    case 3 -> "Under Review";
                    case 0 -> "Terminated";
                    default -> "Unknown";
                };
            }
            
            return EmployeeListDTO.builder()
                    .id(employee.getId())
                    .employeeName(employeeName)
                    .phoneNo(employee.getPhoneNo())
                    .designation(designationName)
                    .dateOfJoining(employee.getDateOfJoining())
                    .maintainer(maintainerName)
                    .employeeStatus(status)
                    .build();
        });
    }

    @Override
    @Transactional
    public boolean save(EmployeeRegistrationRequest employeeDetails) {
        Long currentTenant = com.web.nrs.config.TenantContext.getCurrentTenant();
        long companyId = (currentTenant != null && currentTenant > 0L) ? currentTenant : 1L;

        // 1️⃣ Save Employee
        EmployeeEntity employee = new EmployeeEntity();

        employee.setFirstName(employeeDetails.getFirstName());
        employee.setMiddleName(employeeDetails.getMiddleName());
        employee.setLastName(employeeDetails.getLastName());
        employee.setEmail(employeeDetails.getEmail());
        employee.setPhoneNo(employeeDetails.getPhoneNumber());
        employee.setDesignationId(employeeDetails.getDesignationId());
        employee.setDateOfJoining(employeeDetails.getDateOfJoining());
        employee.setEmpMainterId(employeeDetails.getEmpMainterId());
        employee.setBranch(employeeDetails.getBranch());
        employee.setEmpStatus(1);
        employee.setAuditTimeStamp(LocalDateTime.now());
        employee.setPreviousExperience(employeeDetails.getPreviousExperience());
        employee.setCompanyId(companyId);
        if (employeeDetails.getDateOfBirth() != null) {
            employee.setDateOfBirth(employeeDetails.getDateOfBirth().trim().isEmpty() ? null : employeeDetails.getDateOfBirth());
        }

        employee = employeeRepository.save(employee);

        // 2️⃣ Save Maintainer Assignment (for leave approval)
        if (employee.getEmpMainterId() != null) {
            EmployeeMainterEntity leaveRole = EmployeeMainterEntity.builder()
                    .designationId(employee.getId())
                    .mainterId(employee.getEmpMainterId())
                    .active(1)
                    .auditTimestamp(LocalDateTime.now())
                    .build();
            employeeMainterRepository.save(leaveRole);
        }

        // 3️⃣ Save Login
        LoginEntity login = new LoginEntity();
        login.setId(employee.getId());
        login.setUsername(employeeDetails.getEmail());
        login.setCustomId("NRS-" + employee.getId());
        login.setCompanyId(companyId);
        login.setPassword(passwordEncoder.encode(employeeDetails.getPassword()));

        login = loginRepository.save(login);

        // 4️⃣ Fetch Role
        RoleEntity role = roleRepository.findById(employeeDetails.getRoleId())
                .orElseThrow(() -> new RuntimeException("Role not found"));

        // 5️⃣ Create Composite Key
        UserRoleId userRoleId = new UserRoleId(login.getId(), role.getId());

        // 6️⃣ Create UserRole Mapping
        UserRoleEntity userRole = new UserRoleEntity();
        userRole.setId(userRoleId);
        userRole.setUser(login);     // REQUIRED for @MapsId
        userRole.setRoles(role);     // REQUIRED for @MapsId

        // 7️⃣ Save Mapping
        userRoleRepository.save(userRole);
        return true;
    }


    @Override
    public List<RoleEntity> getAllRoles() {
        return roleRepository.findAll();
    }

    @Override
    public List<DesignationEntity> getAllDesignation() {
        return designationRepository.findAll();
    }

    @Override
    public Optional<EmployeeEntity> getEmployeeByEmailId(String emailId) {
        Optional<EmployeeEntity> empOpt = employeeRepository.findEmployeeByEmail(emailId);
        if (empOpt.isPresent()) {
            return empOpt;
        }
        // Fallback to searching user_login table by username, then fetching employee by ID
        return loginRepository.findByUsername(emailId)
                .flatMap(login -> employeeRepository.findById(login.getId()));
    }

    @Override
    public EmployeeDTO getProfileDetailsByEmailId(String emailId) {
        EmployeeEntity employeeEntity = getEmployeeByEmailId(emailId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        DesignationEntity designationEntity = null;
        if (employeeEntity.getDesignationId() != null) {
            designationEntity = designationRepository.findById(employeeEntity.getDesignationId())
                    .orElse(null);
        }

        return EmployeeDTO.builder().build().getEmployeeDTO(employeeEntity, designationEntity);
    }
    @Override
    @Transactional
    public boolean updateEmployee(EmployeeEntity employee, EmployeeRegistrationRequest employeeDetails, MultipartFile photo) {

        if (employeeDetails.getEmail() != null && !employeeDetails.getEmail().isEmpty()) {
            employee.setEmail(employeeDetails.getEmail());
            // Update LoginEntity username as well
            loginRepository.findById(employee.getId()).ifPresent(login -> {
                login.setUsername(employeeDetails.getEmail());
                loginRepository.save(login);
            });
        }
        if (employeeDetails.getPhoneNo() != null && !employeeDetails.getPhoneNo().isEmpty()) {
            employee.setPhoneNo(employeeDetails.getPhoneNo());
        }
        if (employeeDetails.getAddress() != null && !employeeDetails.getAddress().isEmpty()) {
            employee.setAddress(employeeDetails.getAddress());
        }
        if (employeeDetails.getPostalCode() != null) {
            employee.setPostalCode(employeeDetails.getPostalCode());
        }
        if (employeeDetails.getQualification() != null && !employeeDetails.getQualification().isEmpty()) {
            employee.setQualification(employeeDetails.getQualification());
        }
        if (employeeDetails.getDateOfBirth() != null) {
            employee.setDateOfBirth(employeeDetails.getDateOfBirth().trim().isEmpty() ? null : employeeDetails.getDateOfBirth());
        }

        if (employeeDetails.getDesignation() != null && !employeeDetails.getDesignation().isEmpty()) {
             DesignationEntity designation = designationRepository.findByDesignation(employeeDetails.getDesignation())
                    .orElseThrow(() -> new RuntimeException("Designation not found: " + employeeDetails.getDesignation()));
             employee.setDesignationId(designation.getId());
        }

        employeeRepository.save(employee);
        return true;
    }

    public void uploadProfilePhoto(Long employeeId, MultipartFile photo) {
        EmployeeEntity employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new RuntimeException("Employee not found"));

        if (photo != null && !photo.isEmpty()) {
            try {
                if (employee.getPhoto() != null && !employee.getPhoto().isEmpty()) {
                    try {
                        cloudinaryStorageService.deleteImage(employee.getPhoto());
                    } catch (Exception e) {
                        // ignore error if deletion fails
                    }
                }
                
                String publicId = cloudinaryStorageService.compressAndUploadImage("employee_profiles", photo);
                String url = cloudinaryStorageService.generateUrl(publicId);
                // Store the full URL instead of publicId for easier backwards compatibility rendering in Thymeleaf
                employee.setPhoto(url);
                employeeRepository.save(employee);
            } catch (IOException e) {
                throw new RuntimeException("Failed to upload profile photo", e);
            }
        }
    }

    @Override
    public Optional<EmployeeEntity> findEmployeeById(long id) {
        return employeeRepository.findById(id);
    }

    @Override
    public String punchIn(Long employeeId) {
        // Check if there's already a session for today
        Optional<EmployeeAttendanceEntity> todaysSession = employeeAttendanceRepository.findByEmployeeIdAndAttendanceDate(employeeId, LocalDate.now());
        
        if (todaysSession.isPresent()) {
            EmployeeAttendanceEntity attendance = todaysSession.get();
            if (attendance.getOutTime() == null) {
                return "ALREADY_IN";
            } else {
                // User punched out earlier today, resume session
                attendance.setOutTime(null);
                attendance.setWorkingHours(null);
                attendance.setStatus("IN_PROGRESS");
                employeeAttendanceRepository.save(attendance);
                return "PUNCHED_IN";
            }
        }

        EmployeeAttendanceEntity attendance = EmployeeAttendanceEntity.builder()
                .employeeId(employeeId)
                .inTime(LocalDateTime.now())
                .attendanceDate(LocalDate.now())
                .status("IN_PROGRESS")
                .build();
        
        employeeAttendanceRepository.save(attendance);
        return "PUNCHED_IN";
    }

    @Override
    public String punchOut(Long employeeId) {
        // Find active session
        Optional<EmployeeAttendanceEntity> activeSession = employeeAttendanceRepository.findTopByEmployeeIdAndOutTimeIsNullOrderByInTimeDesc(employeeId);
        if (activeSession.isEmpty()) {
            return "ALREADY_OUT";
        }

        EmployeeAttendanceEntity attendance = activeSession.get();
        LocalDateTime outTime = LocalDateTime.now();
        attendance.setOutTime(outTime);

        // Calculate Working Hours
        java.time.Duration duration = java.time.Duration.between(attendance.getInTime(), outTime);
        long hours = duration.toHours();
        long minutes = duration.toMinutesPart();
        String workingHours = String.format("%02d:%02d", hours, minutes);
        attendance.setWorkingHours(workingHours);

        // Update Status based on 8 hours
        if (hours >= 8) {
            attendance.setStatus("PRESENT");
        } else {
            attendance.setStatus("PARTIAL"); // Or "ABSENT" depending on strictness, using PARTIAL for now
        }

        employeeAttendanceRepository.save(attendance);
        
        return "PUNCHED_OUT";
    }

    @Override
    public String getAttendanceStatus(Long employeeId) {
        Optional<EmployeeAttendanceEntity> activeSession = employeeAttendanceRepository.findTopByEmployeeIdAndOutTimeIsNullOrderByInTimeDesc(employeeId);
        return activeSession.isPresent() ? "IN" : "OUT";
    }

    @Override
    public EmployeeEntity getEmployeeDetailsById(Long id) {
        return employeeRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Employee not found with id: " + id));
    }

    @Override
    @Transactional
    public boolean updateEmployeeById(Long id, EmployeeRegistrationRequest request) {
        EmployeeEntity employee = employeeRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Employee not found with id: " + id));

        if (request.getFirstName() != null && !request.getFirstName().isEmpty()) {
            employee.setFirstName(request.getFirstName());
        }
        if (request.getMiddleName() != null) {
            employee.setMiddleName(request.getMiddleName());
        }
        if (request.getLastName() != null && !request.getLastName().isEmpty()) {
            employee.setLastName(request.getLastName());
        }
        if (request.getEmail() != null && !request.getEmail().isEmpty()) {
            employee.setEmail(request.getEmail());
            // Keep user_login table in sync
            loginRepository.findById(id).ifPresent(login -> {
                login.setUsername(request.getEmail());
                loginRepository.save(login);
            });
        }
        if (request.getPhoneNo() != null && !request.getPhoneNo().isEmpty()) {
            employee.setPhoneNo(request.getPhoneNo());
        }
        if (request.getAddress() != null) {
            employee.setAddress(request.getAddress());
        }
        if (request.getCity() != null) {
            employee.setCity(request.getCity());
        }
        if (request.getState() != null) {
            employee.setState(request.getState());
        }
        if (request.getPostalCode() != null) {
            employee.setPostalCode(request.getPostalCode());
        }
        if (request.getDateOfJoining() != null) {
            employee.setDateOfJoining(request.getDateOfJoining());
        }
        if (request.getDesignationId() != null) {
            employee.setDesignationId(request.getDesignationId());
        }
        if (request.getBranch() != null) {
            employee.setBranch(request.getBranch());
        }
        if (request.getEmpMainterId() != null) {
            employee.setEmpMainterId(request.getEmpMainterId());
            
            // Sync with EmployeeMainterEntity (Leave Approver)
            Optional<EmployeeMainterEntity> existingMainter = employeeMainterRepository
                    .findByDesignationIdAndActiveNot(id, 2);
            
            if (existingMainter.isPresent()) {
                EmployeeMainterEntity mainter = existingMainter.get();
                mainter.setMainterId(request.getEmpMainterId());
                mainter.setAuditTimestamp(LocalDateTime.now());
                employeeMainterRepository.save(mainter);
            } else {
                EmployeeMainterEntity newMainter = EmployeeMainterEntity.builder()
                        .designationId(id)
                        .mainterId(request.getEmpMainterId())
                        .active(1)
                        .auditTimestamp(LocalDateTime.now())
                        .build();
                employeeMainterRepository.save(newMainter);
            }
        }
        if (request.getEmpStatus() != null) {
            employee.setEmpStatus(request.getEmpStatus());
        }
        if (request.getDateOfBirth() != null) {
            employee.setDateOfBirth(request.getDateOfBirth().trim().isEmpty() ? null : request.getDateOfBirth());
        }

        employeeRepository.save(employee);
        return true;
    }

    @Override
    @Transactional
    public boolean softDeleteEmployee(Long id) {
        EmployeeEntity employee = employeeRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Employee not found with id: " + id));
        
        // Set status to 2 (Inactive)
        employee.setEmpStatus(2);
        employeeRepository.save(employee);
        return true;
    }

    @Override
    @Transactional
    public boolean hardDeleteEmployee(Long id) {
        EmployeeEntity employee = employeeRepository.findById(id).orElse(null);
        if (employee == null) {
            return false;
        }

        // 1. Delete matching user login from user_login and user_roles
        loginRepository.findByUsername(employee.getEmail()).ifPresent(login -> {
            // Delete from user_roles
            jdbcTemplate.update("DELETE FROM user_roles WHERE user_id = ?", login.getId());
            // Delete from password_reset_token if any
            jdbcTemplate.update("DELETE FROM password_reset_token WHERE user_id = ?", login.getId());
            // Delete from user_login
            loginRepository.delete(login);
        });

        // 2. Clean up child records referencing employeeinfo id to prevent constraint violation
        jdbcTemplate.update("DELETE FROM post_likes WHERE emp_id = ?", id);
        jdbcTemplate.update("DELETE FROM post_comments WHERE emp_id = ?", id);
        jdbcTemplate.update("DELETE FROM post_activity WHERE emp_id = ?", id);
        jdbcTemplate.update("DELETE FROM work_logs WHERE employee_id = ?", id);
        jdbcTemplate.update("DELETE FROM notification_recipient WHERE recipient_id = ?", id);
        jdbcTemplate.update("DELETE FROM manual_timesheet_requests WHERE employee_id = ? OR approver_id = ?", id, id);
        jdbcTemplate.update("DELETE FROM employee_attendance WHERE employee_id = ?", id);
        jdbcTemplate.update("DELETE FROM employee_leave WHERE empMaintainerId = ?", id);
        jdbcTemplate.update("DELETE FROM expenses WHERE created_by = ?", id);
        jdbcTemplate.update("DELETE FROM inquiry WHERE given_by_id = ? OR created_by = ?", id, id);
        
        // Also update any child mappings in employeemainter
        jdbcTemplate.update("DELETE FROM employeemainter WHERE designationid = ? OR mainterid = ?", id, id);

        // 3. Delete the employee profile itself from employeeinfo
        employeeRepository.delete(employee);
        
        return true;
    }

    @Override
    public Page<TimesheetDTO> getTimesheetRecords(Long employeeId, String employeeName, LocalDate startDate, LocalDate endDate, Pageable pageable) {
        Page<EmployeeAttendanceEntity> attendancePage = employeeAttendanceRepository.findFilteredAttendance(
                employeeId, employeeName, startDate, endDate, pageable);

        return attendancePage.map(attendance -> {
            String empName = "-";
            if (attendance.getEmployee() != null) {
                empName = attendance.getEmployee().getFullName();
            } else if (attendance.getEmployeeId() != null) {
                empName = employeeRepository.findById(attendance.getEmployeeId())
                        .map(EmployeeEntity::getFullName)
                        .orElse("-");
            }

            return TimesheetDTO.builder()
                    .id(attendance.getId())
                    .employeeName(empName)
                    .inTime(attendance.getInTime())
                    .outTime(attendance.getOutTime())
                    .workingHours(attendance.getWorkingHours())
                    .status(attendance.getStatus())
                    .attendanceDate(attendance.getAttendanceDate())
                    .build();
        });
    }

    @Override
    public String calculateTotalWorkingHours(Long employeeId, String employeeName, LocalDate startDate, LocalDate endDate) {
        List<EmployeeAttendanceEntity> records = employeeAttendanceRepository.findAllFilteredAttendance(
                employeeId, employeeName, startDate, endDate);

        long totalMinutes = 0;
        for (EmployeeAttendanceEntity record : records) {
            String wh = record.getWorkingHours();
            if (wh != null && wh.contains(":")) {
                try {
                    String[] parts = wh.split(":");
                    long hours = Long.parseLong(parts[0]);
                    long mins = Long.parseLong(parts[1]);
                    totalMinutes += (hours * 60) + mins;
                } catch (Exception e) {
                    // Ignore parse errors for a specific row
                }
            }
        }

        long finalHours = totalMinutes / 60;
        long finalMins = totalMinutes % 60;
        return String.format("%02d:%02d", finalHours, finalMins);
    }

    @Override
    @Transactional
    public boolean editTimesheetRecord(Long timesheetId, LocalDateTime inTime, LocalDateTime outTime) {
        EmployeeAttendanceEntity attendance = employeeAttendanceRepository.findById(timesheetId)
                .orElseThrow(() -> new RuntimeException("Attendance record not found with id: " + timesheetId));

        if (inTime != null) {
            attendance.setInTime(inTime);
        }
        if (outTime != null) {
            attendance.setOutTime(outTime);
        }

        if (attendance.getInTime() != null && attendance.getOutTime() != null) {
            java.time.Duration duration = java.time.Duration.between(attendance.getInTime(), attendance.getOutTime());
            long hours = duration.toHours();
            long minutes = duration.toMinutesPart();
            String workingHours = String.format("%02d:%02d", hours, minutes);
            attendance.setWorkingHours(workingHours);

            if (hours >= 8) {
                attendance.setStatus("PRESENT");
            } else {
                attendance.setStatus("PARTIAL");
            }
        } else {
            attendance.setWorkingHours(null);
            attendance.setStatus("IN_PROGRESS");
        }

        employeeAttendanceRepository.save(attendance);
        return true;
    }

    @Override
    @Transactional
    public boolean deleteTimesheetRecord(Long timesheetId) {
        if (!employeeAttendanceRepository.existsById(timesheetId)) {
            return false;
        }
        employeeAttendanceRepository.deleteById(timesheetId);
        return true;
    }

    @Override
    public List<EmployeeEntity> getDealerEmployees() {
        return employeeRepository.findDealers();
    }

    @Override
    public List<EmployeeEntity> getActiveApprovers() {
        List<EmployeeMainterEntity> activeRoles = employeeMainterRepository.findByActiveNot(2);
        List<Long> approverIds = activeRoles.stream()
                .map(EmployeeMainterEntity::getMainterId)
                .distinct()
                .collect(Collectors.toList());
        return employeeRepository.findAllById(approverIds);
    }

    @Override
    @Transactional
    public void createManualTimesheetRequest(Long employeeId, LocalDate date, LocalDateTime inTime, LocalDateTime outTime, String reason, Long approverId) {
        ManualTimesheetRequestEntity request = ManualTimesheetRequestEntity.builder()
                .employeeId(employeeId)
                .attendanceDate(date)
                .inTime(inTime)
                .outTime(outTime)
                .reason(reason)
                .approverId(approverId)
                .status("Pending")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
        
        manualTimesheetRequestRepository.save(request);

        String empName = employeeRepository.findById(employeeId)
                .map(emp -> Stream.of(emp.getFirstName(), emp.getLastName())
                        .filter(s -> s != null && !s.isBlank())
                        .collect(Collectors.joining(" ")))
                .orElse("Employee");

        String msg = String.format("%s requested a manual timesheet entry for %s. Reason: %s", empName, date.toString(), reason);
        
        List<Long> superAdmins = userRoleRepository.findUserIdsByRoleId("SUPERADMIN");
        
        List<Long> recipients = new java.util.ArrayList<>();
        recipients.add(approverId);
        for (Long adminId : superAdmins) {
            if (!recipients.contains(adminId)) {
                recipients.add(adminId);
            }
        }

        eventPublisher.publishEvent(new com.web.nrs.notification.event.NotificationEvent(
                this,
                "TIMESHEET_REQUESTED",
                "New Manual Timesheet Request",
                msg,
                "/NRS/timesheet",
                recipients
        ));
    }

    @Override
    public List<java.util.Map<String, Object>> getManualRequestsForEmployee(Long employeeId) {
        List<ManualTimesheetRequestEntity> reqs = manualTimesheetRequestRepository.findByEmployeeIdOrderByCreatedAtDesc(employeeId);
        return reqs.stream().map(req -> {
            java.util.Map<String, Object> map = new java.util.HashMap<>();
            map.put("id", req.getId());
            map.put("attendanceDate", req.getAttendanceDate());
            map.put("inTime", req.getInTime());
            map.put("outTime", req.getOutTime());
            map.put("reason", req.getReason());
            map.put("status", req.getStatus());
            map.put("rejectReason", req.getRejectReason() != null ? req.getRejectReason() : "");
            
            String empName = employeeRepository.findById(req.getEmployeeId())
                    .map(emp -> Stream.of(emp.getFirstName(), emp.getLastName())
                            .filter(s -> s != null && !s.isBlank())
                            .collect(Collectors.joining(" ")))
                    .orElse("Unknown");
            map.put("employeeName", empName);

            String approverName = employeeRepository.findById(req.getApproverId())
                    .map(emp -> Stream.of(emp.getFirstName(), emp.getLastName())
                            .filter(s -> s != null && !s.isBlank())
                            .collect(Collectors.joining(" ")))
                    .orElse("Unknown");
            map.put("approverName", approverName);
            return map;
        }).collect(Collectors.toList());
    }

    @Override
    public List<java.util.Map<String, Object>> getAllManualRequests() {
        List<ManualTimesheetRequestEntity> reqs = manualTimesheetRequestRepository.findAll(org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "createdAt"));
        return reqs.stream().map(req -> {
            java.util.Map<String, Object> map = new java.util.HashMap<>();
            map.put("id", req.getId());
            map.put("attendanceDate", req.getAttendanceDate());
            map.put("inTime", req.getInTime());
            map.put("outTime", req.getOutTime());
            map.put("reason", req.getReason());
            map.put("status", req.getStatus());
            map.put("rejectReason", req.getRejectReason() != null ? req.getRejectReason() : "");
            
            String empName = employeeRepository.findById(req.getEmployeeId())
                    .map(emp -> Stream.of(emp.getFirstName(), emp.getLastName())
                            .filter(s -> s != null && !s.isBlank())
                            .collect(Collectors.joining(" ")))
                    .orElse("Unknown");
            map.put("employeeName", empName);

            String approverName = employeeRepository.findById(req.getApproverId())
                    .map(emp -> Stream.of(emp.getFirstName(), emp.getLastName())
                            .filter(s -> s != null && !s.isBlank())
                            .collect(Collectors.joining(" ")))
                    .orElse("Unknown");
            map.put("approverName", approverName);
            return map;
        }).collect(Collectors.toList());
    }

    @Override
    public List<java.util.Map<String, Object>> getPendingManualRequestsForApprover(Long approverId, boolean isSuperAdmin) {
        List<ManualTimesheetRequestEntity> reqs;
        if (isSuperAdmin) {
            reqs = manualTimesheetRequestRepository.findByStatusOrderByCreatedAtDesc("Pending");
        } else {
            reqs = manualTimesheetRequestRepository.findByApproverIdAndStatusOrderByCreatedAtDesc(approverId, "Pending");
        }
        return reqs.stream().map(req -> {
            java.util.Map<String, Object> map = new java.util.HashMap<>();
            map.put("id", req.getId());
            map.put("attendanceDate", req.getAttendanceDate());
            map.put("inTime", req.getInTime());
            map.put("outTime", req.getOutTime());
            map.put("reason", req.getReason());
            
            String empName = employeeRepository.findById(req.getEmployeeId())
                    .map(emp -> Stream.of(emp.getFirstName(), emp.getLastName())
                            .filter(s -> s != null && !s.isBlank())
                            .collect(Collectors.joining(" ")))
                    .orElse("Unknown");
            map.put("employeeName", empName);
            return map;
        }).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public void approveManualTimesheetRequest(Long requestId, String approverEmail) {
        ManualTimesheetRequestEntity request = manualTimesheetRequestRepository.findById(requestId)
                .orElseThrow(() -> new RuntimeException("Request not found"));
        
        if (!"Pending".equalsIgnoreCase(request.getStatus())) {
            throw new RuntimeException("Request has already been processed");
        }
        
        request.setStatus("Approved");
        request.setUpdatedAt(LocalDateTime.now());
        manualTimesheetRequestRepository.save(request);

        Optional<EmployeeAttendanceEntity> attendanceOpt = employeeAttendanceRepository
                .findByEmployeeIdAndAttendanceDate(request.getEmployeeId(), request.getAttendanceDate());
        
        EmployeeAttendanceEntity attendance = attendanceOpt.orElseGet(() -> EmployeeAttendanceEntity.builder()
                .employeeId(request.getEmployeeId())
                .attendanceDate(request.getAttendanceDate())
                .build());
        
        attendance.setInTime(request.getInTime());
        attendance.setOutTime(request.getOutTime());
        
        if (request.getInTime() != null && request.getOutTime() != null) {
            java.time.Duration duration = java.time.Duration.between(request.getInTime(), request.getOutTime());
            long hours = duration.toHours();
            long minutes = duration.toMinutesPart();
            String workingHours = String.format("%02d:%02d", hours, minutes);
            attendance.setWorkingHours(workingHours);
            
            if (hours >= 8) {
                attendance.setStatus("PRESENT");
            } else {
                attendance.setStatus("PARTIAL");
            }
        } else {
            attendance.setWorkingHours(null);
            attendance.setStatus("IN_PROGRESS");
        }
        
        employeeAttendanceRepository.save(attendance);

        String msg = String.format("Your manual timesheet entry request for %s has been Approved.", request.getAttendanceDate().toString());
        List<Long> recipients = new java.util.ArrayList<>();
        recipients.add(request.getEmployeeId());
        
        List<Long> superAdmins = userRoleRepository.findUserIdsByRoleId("SUPERADMIN");
        for (Long adminId : superAdmins) {
            if (!recipients.contains(adminId)) {
                recipients.add(adminId);
            }
        }

        eventPublisher.publishEvent(new com.web.nrs.notification.event.NotificationEvent(
                this,
                "TIMESHEET_APPROVED",
                "Manual Timesheet Approved",
                msg,
                "/NRS/timesheet",
                recipients
        ));
    }

    @Override
    @Transactional
    public void rejectManualTimesheetRequest(Long requestId, String reason, String approverEmail) {
        ManualTimesheetRequestEntity request = manualTimesheetRequestRepository.findById(requestId)
                .orElseThrow(() -> new RuntimeException("Request not found"));
        
        if (!"Pending".equalsIgnoreCase(request.getStatus())) {
            throw new RuntimeException("Request has already been processed");
        }
        
        request.setStatus("Rejected");
        request.setRejectReason(reason);
        request.setUpdatedAt(LocalDateTime.now());
        manualTimesheetRequestRepository.save(request);

        String msg = String.format("Your manual timesheet entry request for %s has been Rejected. Reason: %s", request.getAttendanceDate().toString(), reason);
        List<Long> recipients = new java.util.ArrayList<>();
        recipients.add(request.getEmployeeId());
        
        List<Long> superAdmins = userRoleRepository.findUserIdsByRoleId("SUPERADMIN");
        for (Long adminId : superAdmins) {
            if (!recipients.contains(adminId)) {
                recipients.add(adminId);
            }
        }

        eventPublisher.publishEvent(new com.web.nrs.notification.event.NotificationEvent(
                this,
                "TIMESHEET_REJECTED",
                "Manual Timesheet Rejected",
                msg,
                "/NRS/timesheet",
                recipients
        ));
    }

    @Override
    @Transactional
    public void deleteManualTimesheetRequest(Long requestId) {
        ManualTimesheetRequestEntity request = manualTimesheetRequestRepository.findById(requestId)
                .orElseThrow(() -> new RuntimeException("Request not found"));
        
        manualTimesheetRequestRepository.delete(request);
    }

    @Override
    public List<java.util.Map<String, Object>> getEmployeeIdAndNames() {
        List<EmployeeEntity> list = employeeRepository.findAll();
        return list.stream().map(emp -> {
            java.util.Map<String, Object> map = new java.util.HashMap<>();
            map.put("id", emp.getId());
            map.put("employeeName", emp.getFullName());
            return map;
        }).collect(Collectors.toList());
    }

    @Override
    public org.springframework.data.domain.Page<com.web.nrs.dto.MissingTimesheetDTO> getMissingTimesheets(
            Long employeeId, String employeeName, LocalDate startDate, LocalDate endDate, org.springframework.data.domain.Pageable pageable) {
        
        List<com.web.nrs.dto.MissingTimesheetDTO> missingList = new java.util.ArrayList<>();
        
        LocalDate start = (startDate != null) ? startDate : (endDate != null ? endDate.minusDays(6) : LocalDate.now().minusDays(6));
        LocalDate end = (endDate != null) ? endDate : LocalDate.now();
        
        if (start.isAfter(end)) {
            LocalDate temp = start;
            start = end;
            end = temp;
        }

        // Fetch designation list to map designation names
        java.util.Map<Long, String> designationMap = new java.util.HashMap<>();
        designationRepository.findAll().forEach(d -> designationMap.put(d.getId(), d.getDesignation()));

        // Fetch employees
        List<EmployeeEntity> employees = new java.util.ArrayList<>();
        if (employeeId != null) {
            employeeRepository.findById(employeeId).ifPresent(employees::add);
        } else {
            List<EmployeeEntity> all = employeeRepository.findAll();
            for (EmployeeEntity emp : all) {
                // Check if active (empStatus is 1)
                boolean isActive = emp.getEmpStatus() != null && (emp.getEmpStatus() == 1 || "1".equals(String.valueOf(emp.getEmpStatus())));
                if (isActive) {
                    if (employeeName != null && !employeeName.trim().isEmpty()) {
                        String fullName = emp.getFullName();
                        if (fullName != null && fullName.toLowerCase().contains(employeeName.toLowerCase().trim())) {
                            employees.add(emp);
                        }
                    } else {
                        employees.add(emp);
                    }
                }
            }
        }

        // Iterate dates descending
        for (LocalDate date = end; !date.isBefore(start); date = date.minusDays(1)) {
            // Do not flag Sunday as missing
            if (date.getDayOfWeek() == java.time.DayOfWeek.SUNDAY) {
                continue;
            }
            for (EmployeeEntity emp : employees) {
                // If date is before date of joining, skip
                if (emp.getDateOfJoining() != null && date.isBefore(emp.getDateOfJoining())) {
                    continue;
                }
                
                boolean hasAttendance = employeeAttendanceRepository.findByEmployeeIdAndAttendanceDate(emp.getId(), date).isPresent();
                if (!hasAttendance) {
                    String desigName = emp.getDesignationId() != null ? designationMap.get(emp.getDesignationId()) : "Employee";
                    missingList.add(com.web.nrs.dto.MissingTimesheetDTO.builder()
                            .employeeId(emp.getId())
                            .employeeName(emp.getFullName())
                            .missingDate(date)
                            .designation(desigName)
                            .status("Missing")
                            .build());
                }
            }
        }

        // Wrap list in page
        int startIdx = (int) pageable.getOffset();
        int endIdx = Math.min((startIdx + pageable.getPageSize()), missingList.size());
        
        List<com.web.nrs.dto.MissingTimesheetDTO> pageContent;
        if (startIdx <= missingList.size()) {
            pageContent = missingList.subList(startIdx, endIdx);
        } else {
            pageContent = java.util.Collections.emptyList();
        }

        return new org.springframework.data.domain.PageImpl<>(pageContent, pageable, missingList.size());
    }
}

