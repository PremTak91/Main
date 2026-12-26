package com.web.nrs.controller;

import com.web.nrs.dto.EmployeeListDTO;
import com.web.nrs.utils.ApiResponse;
import com.web.nrs.utils.PaginationUtils;
import com.web.nrs.entity.EmployeeEntity;
import com.web.nrs.entity.EmployeeMainterEntity;
import com.web.nrs.model.EmployeeRegistrationRequest;
import com.web.nrs.repository.EmployeeMainterRepository;
import com.web.nrs.repository.EmployeeRepository;
import com.web.nrs.repository.LoginRepository;
import com.web.nrs.service.EmployeeService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/employee")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN')")
public class EmployeeController {

    private final EmployeeService employeeService;
    private final EmployeeMainterRepository employeeMainterRepository;
    private final EmployeeRepository employeeRepository;
    private final LoginRepository loginRepository;

    @GetMapping
    public String viewEmployeeManagement(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir,
            Model model
    ) {
        Long currentTenant = com.web.nrs.config.TenantContext.getCurrentTenant();
        Long rootAdminEmployeeId = null;
        if (currentTenant != null && currentTenant > 0L) {
            rootAdminEmployeeId = employeeService.ensureRootAdminEmployee(currentTenant);
        }

        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<EmployeeListDTO> employeePage = employeeService.getAllEmployees(pageable);
        
        // Load potential maintainers (Admins, Managers, etc.)
        List<EmployeeEntity> allEmployees = employeeRepository.findAll();
        List<Map<String, Object>> maintainerList = allEmployees.stream()
                .map(emp -> {
                    Map<String, Object> maintainerMap = new HashMap<>();
                    maintainerMap.put("id", emp.getId());
                    maintainerMap.put("name", emp.getFullName());
                    return maintainerMap;
                })
                .filter(m -> m.get("name") != null && !m.get("name").toString().isBlank())
                .collect(Collectors.toList());

        Long defaultMaintainerId = null;
        if (rootAdminEmployeeId != null && maintainerList.size() <= 1) {
            final Long targetId = rootAdminEmployeeId;
            boolean existsInList = maintainerList.stream().anyMatch(m -> targetId.equals(m.get("id")));
            if (existsInList) {
                defaultMaintainerId = targetId;
            }
        }
        
        model.addAttribute("employees", employeePage.getContent());
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", employeePage.getTotalPages());
        model.addAttribute("totalItems", employeePage.getTotalElements());
        model.addAttribute("pageSize", size);
        model.addAttribute("sortBy", sortBy);
        model.addAttribute("sortDir", sortDir);
        model.addAttribute("reverseSortDir", sortDir.equals("asc") ? "desc" : "asc");
        model.addAttribute("maintainers", maintainerList);
        model.addAttribute("defaultMaintainerId", defaultMaintainerId);
        model.addAttribute("rolesList", employeeService.getAllRoles());
        model.addAttribute("designationList", employeeService.getAllDesignation());
        model.addAttribute("branches", employeeService.getBranchesForCurrentCompany());
        
        return "employee";
    }

    @GetMapping("/{id}")
    @ResponseBody
    public ResponseEntity<ApiResponse> getEmployeeById(@PathVariable Long id) {
        try {
            EmployeeEntity employee = employeeService.getEmployeeDetailsById(id);
            Map<String, Object> data = new HashMap<>();
            data.put("employee", employee);

            loginRepository.findById(id).ifPresent(login -> {
                if (!login.getUserRoles().isEmpty()) {
                    Long roleId = login.getUserRoles().iterator().next().getRoles().getId();
                    data.put("roleId", roleId);
                }
            });

            return ResponseEntity.ok(ApiResponse.success("Employee fetched", data));
        } catch (Exception e) {
            return ResponseEntity.status(404).body(ApiResponse.error("Employee not found"));
        }
    }

    @PutMapping("/{id}")
    @ResponseBody
    public ResponseEntity<ApiResponse> updateEmployee(
            @PathVariable Long id,
            @RequestBody EmployeeRegistrationRequest request) {
        try {
            boolean updated = employeeService.updateEmployeeById(id, request);
            if (updated) {
                return ResponseEntity.ok(ApiResponse.success("Employee updated successfully"));
            } else {
                return ResponseEntity.badRequest().body(ApiResponse.error("Failed to update employee"));
            }
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @DeleteMapping("/{id}")
    @ResponseBody
    public ResponseEntity<ApiResponse> deleteEmployee(@PathVariable Long id) {
        try {
            boolean isSuperAdmin = org.springframework.security.core.context.SecurityContextHolder.getContext()
                    .getAuthentication().getAuthorities().stream()
                    .anyMatch(a -> a.getAuthority().equals("ROLE_SUPERADMIN") || a.getAuthority().equals("SUPERADMIN"));

            boolean deleted;
            if (isSuperAdmin) {
                deleted = employeeService.hardDeleteEmployee(id);
            } else {
                deleted = employeeService.softDeleteEmployee(id);
            }

            if (deleted) {
                return ResponseEntity.ok(ApiResponse.success(isSuperAdmin ? "Employee and all related details hard-deleted successfully" : "Employee soft-deleted successfully"));
            } else {
                return ResponseEntity.badRequest().body(ApiResponse.error("Failed to delete employee"));
            }
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }
}
