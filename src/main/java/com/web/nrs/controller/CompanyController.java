package com.web.nrs.controller;

import com.web.nrs.entity.CompanyEntity;
import com.web.nrs.repository.CompanyRepository;
import com.web.nrs.service.CloudinaryStorageService;
import com.web.nrs.service.CompanyModuleService;
import com.web.nrs.service.CompanyService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/companies")
public class CompanyController {

    @Autowired
    private CompanyService companyService;

    @Autowired
    private CompanyRepository companyRepository;

    @Autowired
    private CompanyModuleService companyModuleService;

    @Autowired
    private CloudinaryStorageService cloudinaryStorageService;

    @GetMapping
    @PreAuthorize("hasRole('SUPERADMIN')")
    public List<CompanyEntity> getAllCompanies(@RequestParam(required = false, defaultValue = "false") boolean includeDeleted) {
        if (includeDeleted) {
            return companyRepository.findAll();
        }
        return companyRepository.findByDeletedFalse();
    }

    @GetMapping("/summary")
    @PreAuthorize("hasRole('SUPERADMIN')")
    public ResponseEntity<?> getCompanySummaries(@RequestParam(required = false, defaultValue = "false") boolean includeDeleted) {
        return ResponseEntity.ok(companyService.getCompanySummaries(includeDeleted));
    }

    @PostMapping
    @PreAuthorize("hasRole('SUPERADMIN')")
    public ResponseEntity<?> createCompany(@RequestBody Map<String, String> request) {
        String name = request.get("name");
        String adminEmail = request.get("adminEmail");
        String adminPassword = request.get("adminPassword");

        if (name == null || adminEmail == null || adminPassword == null) {
            return ResponseEntity.badRequest().body("Name, adminEmail, and adminPassword are required");
        }

        try {
            CompanyEntity company = companyService.createCompany(request);
            return ResponseEntity.ok(company);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Failed to create company: " + e.getMessage());
        }
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SUPERADMIN')")
    public ResponseEntity<?> updateCompany(@PathVariable Long id, @RequestBody Map<String, String> request) {
        CompanyEntity company = companyService.updateCompany(id, request);
        return ResponseEntity.ok(company);
    }

    @PostMapping("/{id}/logo")
    @PreAuthorize("hasRole('SUPERADMIN')")
    public ResponseEntity<?> uploadLogo(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        try {
            String objectKey = cloudinaryStorageService.compressAndUploadImage("company_logos", file);
            String logoUrl = cloudinaryStorageService.generateUrl(objectKey);
            Map<String, String> map = new HashMap<>();
            map.put("logo", logoUrl);
            companyService.updateCompany(id, map);
            return ResponseEntity.ok(Map.of("logoUrl", logoUrl));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Failed to upload logo: " + e.getMessage());
        }
    }

    @PostMapping("/{id}/policy")
    @PreAuthorize("hasRole('SUPERADMIN')")
    public ResponseEntity<?> uploadPolicyDocument(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        try {
            Map<String, String> uploadResult = cloudinaryStorageService.uploadDocument("company_policies", file);
            String policyUrl = uploadResult.get("url");
            Map<String, String> map = new HashMap<>();
            map.put("policyDoc", policyUrl);
            companyService.updateCompany(id, map);
            return ResponseEntity.ok(Map.of("policyUrl", policyUrl));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Failed to upload policy document: " + e.getMessage());
        }
    }

    @GetMapping("/{id}/dashboard")
    @PreAuthorize("hasRole('SUPERADMIN')")
    public ResponseEntity<?> getCompanyDashboard(
            @PathVariable Long id,
            @RequestParam(required = false, defaultValue = "ALL") String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false, defaultValue = "0") int page,
            @RequestParam(required = false, defaultValue = "15") int size) {
        return ResponseEntity.ok(companyService.getCompanyDashboard(id, type, fromDate, toDate, page, size));
    }

    @PutMapping("/{id}/subscription")
    @PreAuthorize("hasRole('SUPERADMIN')")
    public ResponseEntity<?> updateSubscription(@PathVariable Long id, @RequestBody Map<String, String> request) {
        try {
            companyService.updateSubscription(id, request);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @PutMapping("/{id}/modules")
    @PreAuthorize("hasRole('SUPERADMIN')")
    public ResponseEntity<?> updateModules(@PathVariable Long id, @RequestBody Map<String, Boolean> moduleUpdates) {
        companyModuleService.updateModules(id, moduleUpdates);
        List<String> enabled = moduleUpdates.entrySet().stream()
                .filter(e -> Boolean.TRUE.equals(e.getValue()))
                .map(Map.Entry::getKey).sorted().collect(Collectors.toList());
        List<String> disabled = moduleUpdates.entrySet().stream()
                .filter(e -> Boolean.FALSE.equals(e.getValue()))
                .map(Map.Entry::getKey).sorted().collect(Collectors.toList());
        companyService.logAudit(id, "MODULES_UPDATED",
                "Enabled: " + (enabled.isEmpty() ? "none" : String.join(", ", enabled)) +
                        " | Disabled: " + (disabled.isEmpty() ? "none" : String.join(", ", disabled)));
        return ResponseEntity.ok().build();
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('SUPERADMIN')")
    public ResponseEntity<?> updateStatus(@PathVariable Long id, @RequestBody Map<String, String> request) {
        String status = request.get("status");
        companyService.updateCompany(id, null, status);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{id}/admins/{adminId}/reset-password")
    @PreAuthorize("hasRole('SUPERADMIN')")
    public ResponseEntity<?> resetAdminPassword(
            @PathVariable Long id,
            @PathVariable Long adminId,
            @RequestBody Map<String, String> request) {
        try {
            companyService.resetAdminPassword(id, adminId, request.get("newPassword"));
            return ResponseEntity.ok(Map.of("message", "Admin password reset successfully"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('SUPERADMIN')")
    public ResponseEntity<?> deleteCompany(@PathVariable Long id) {
        companyService.softDeleteCompany(id);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{id}/restore")
    @PreAuthorize("hasRole('SUPERADMIN')")
    public ResponseEntity<?> restoreCompany(@PathVariable Long id) {
        companyService.restoreCompany(id);
        return ResponseEntity.ok().build();
    }
}
