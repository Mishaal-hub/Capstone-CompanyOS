package com.companyos.backend.service.impl;

import com.companyos.backend.entity.Company;
import com.companyos.backend.exception.ResourceNotFoundException;
import com.companyos.backend.repository.CompanyRepository;
import com.companyos.backend.security.TenantContext;
import com.companyos.backend.service.CompanyService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CompanyServiceImpl implements CompanyService {

    private final CompanyRepository companyRepository;

    public CompanyServiceImpl(CompanyRepository companyRepository) {
        this.companyRepository = companyRepository;
    }

    @Override
    @Transactional
    public Company createCompany(Company company) {
        Long orgId = TenantContext.getRequiredTenantId();
        // Always stamp the organizationId from the authenticated context
        company.setOrganizationId(orgId);
        return companyRepository.save(company);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Company> getAllCompanies() {
        Long orgId = TenantContext.getRequiredTenantId();
        return companyRepository.findByOrganizationId(orgId);
    }

    @Override
    @Transactional(readOnly = true)
    public Company getCompanyById(Long id) {
        Long orgId = TenantContext.getRequiredTenantId();
        return companyRepository.findByCompanyIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Company", "id", id));
    }

    @Override
    @Transactional
    public Company updateCompany(Long id, Company company) {
        Long orgId = TenantContext.getRequiredTenantId();
        Company existing = companyRepository.findByCompanyIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Company", "id", id));

        existing.setCompanyName(company.getCompanyName());
        if (company.getEmail()    != null) existing.setEmail(company.getEmail());
        if (company.getPhone()    != null) existing.setPhone(company.getPhone());
        if (company.getAddress()  != null) existing.setAddress(company.getAddress());
        if (company.getWebsite()  != null) existing.setWebsite(company.getWebsite());
        if (company.getIndustry() != null) existing.setIndustry(company.getIndustry());
        if (company.getLogoUrl()  != null) existing.setLogoUrl(company.getLogoUrl());
        // Never allow changing organizationId
        return companyRepository.save(existing);
    }

    @Override
    @Transactional
    public void deleteCompany(Long id) {
        Long orgId = TenantContext.getRequiredTenantId();
        Company existing = companyRepository.findByCompanyIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Company", "id", id));
        companyRepository.delete(existing);
    }
}
