package com.web.nrs.repository;

import com.web.nrs.entity.CompanySubscriptionHistoryEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CompanySubscriptionHistoryRepository extends JpaRepository<CompanySubscriptionHistoryEntity, Long> {
    List<CompanySubscriptionHistoryEntity> findTop20ByCompanyIdOrderByCreatedAtDesc(Long companyId);
}
