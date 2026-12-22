package com.nitj.billing.dto;

public record TenantOnboardRequest(String companyName, String adminEmail, String password) {
}
