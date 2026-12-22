package com.nitj.billing.dto;

import com.nitj.billing.model.Tenant;

public record TenantResponse(Long id, String companyName, String adminEmail){
    public static TenantResponse from(Tenant tenant) {
        return new TenantResponse(tenant.getId(), tenant.getCompanyName(), tenant.getAdminEmail());
    }
}
