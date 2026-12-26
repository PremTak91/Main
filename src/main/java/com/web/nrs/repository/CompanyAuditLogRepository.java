package com.web.nrs.repository;

import com.web.nrs.entity.CompanyAuditLogEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CompanyAuditLogRepository extends JpaRepository<CompanyAuditLogEntity, Long> {
    List<CompanyAuditLogEntity> findTop30ByCompanyIdOrderByCreatedAtDesc(Long companyId);
    List<CompanyAuditLogEntity> findTop100ByCompanyIdOrderByCreatedAtDesc(Long companyId);
}
