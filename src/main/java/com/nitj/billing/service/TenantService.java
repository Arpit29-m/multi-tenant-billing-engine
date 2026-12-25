package com.nitj.billing.service;

import com.nitj.billing.dto.TenantOnboardRequest;
import com.nitj.billing.exception.BadRequestException;
import com.nitj.billing.exception.ConflictException;
import com.nitj.billing.model.Tenant;
import com.nitj.billing.repository.TenantRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

@Service
public class TenantService {
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_BYTES = 72;

    @Autowired
    private TenantRepository tenantRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private String dummyHash;

    @PostConstruct
    void initDummyHash() {
        this.dummyHash = passwordEncoder.encode("not-a-real-password");
    }

    public Tenant onboardTenant(TenantOnboardRequest request) {
        if (request == null || isBlank(request.companyName()) || isBlank(request.adminEmail())) {
            throw new BadRequestException("Company name and admin email are required.");
        }
        String password = request.password();
        if (password == null || password.length() < MIN_PASSWORD_LENGTH
                || password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new BadRequestException("Password must be at least " + MIN_PASSWORD_LENGTH
                    + " characters and at most " + MAX_PASSWORD_BYTES + " bytes.");
        }
        String email = request.adminEmail().trim().toLowerCase(Locale.ROOT);
        String company = request.companyName().trim();
        if (tenantRepository.existsByAdminEmailIgnoreCase(email)) {
            throw new ConflictException("A business with this email is already registered!");
        }
        if (tenantRepository.existsByCompanyNameIgnoreCase(company)) {
            throw new ConflictException("A business with this company name is already registered!");
        }
        Tenant tenant = new Tenant();
        tenant.setCompanyName(company);
        tenant.setAdminEmail(email);
        tenant.setPasswordHash(passwordEncoder.encode(password));
        try {
            return tenantRepository.saveAndFlush(tenant);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("A business with this email or company name is already registered!");
        }
    }
    public Optional<Tenant> authenticate(String email, String password) {
        Optional<Tenant> found = (email == null || password == null)
                ? Optional.empty()
                : tenantRepository.findByAdminEmailIgnoreCase(email.trim());
        String hash = found.map(Tenant::getPasswordHash).orElse(dummyHash);
        boolean matches = password != null && passwordEncoder.matches(password, hash);
        return found.filter(t -> matches && t.getPasswordHash() != null);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}