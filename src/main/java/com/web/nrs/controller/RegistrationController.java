package com.web.nrs.controller;

import com.web.nrs.config.TenantContext;
import com.web.nrs.model.EmployeeRegistrationRequest;
import com.web.nrs.service.EmployeeService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.function.Supplier;

@Controller
@RequestMapping("/registration")
@AllArgsConstructor
public class RegistrationController {

    private final EmployeeService employeeService;

    @GetMapping()
    public String registrationPage(Model model) {
        return withFallbackTenant(() -> {
            model.addAttribute("rolesList", employeeService.getAllRoles());
            model.addAttribute("designationList", employeeService.getAllDesignation());
            return "registration";
        });
    }

    @PostMapping()
    public ResponseEntity<?> registerEmployee(
            @ModelAttribute EmployeeRegistrationRequest employeeDetails) {
        return withFallbackTenant(() -> {
            if (employeeService.getEmployeeByEmailId(employeeDetails.getEmail()).isPresent()) {
                return ResponseEntity.badRequest().body("Email id already available in db");
            }

            try {
                employeeService.save(employeeDetails);
                return ResponseEntity.ok("Employee registered successfully");
            } catch (RuntimeException ex) {
                return ResponseEntity.badRequest().body(ex.getMessage());
            }
        });
    }

    /**
     * Ensures a valid tenant ID is present before transactional Hibernate calls
     * so unauthenticated registration defaults to company 1 instead of tenant 0.
     */
    private <T> T withFallbackTenant(Supplier<T> action) {
        Long previousTenant = TenantContext.getCurrentTenant();
        boolean overridden = false;
        if (previousTenant == null || previousTenant <= 0L) {
            TenantContext.setCurrentTenant(1L);
            overridden = true;
        }
        try {
            return action.get();
        } finally {
            if (overridden) {
                if (previousTenant != null) {
                    TenantContext.setCurrentTenant(previousTenant);
                } else {
                    TenantContext.clear();
                }
            }
        }
    }
}
