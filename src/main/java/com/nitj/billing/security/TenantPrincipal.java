package com.nitj.billing.security;

public record TenantPrincipal(Long tenantId, String username) {
}
