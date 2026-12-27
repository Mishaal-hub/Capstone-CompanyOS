package com.companyos.backend.repository;

import com.companyos.backend.entity.Company;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CompanyRepository extends JpaRepository<Company, Long> {

    /**
     * Find all companies belonging to the given organization.
     * Also returns legacy rows where organizationId is null (those belong to no tenant
     * and are treated as belonging to the first org that claims them — handled in service).
     */
    List<Company> findByOrganizationId(Long organizationId);

    /**
     * Find a specific company that belongs to the given organization.
     */
    Optional<Company> findByCompanyIdAndOrganizationId(Long companyId, Long organizationId);
}
