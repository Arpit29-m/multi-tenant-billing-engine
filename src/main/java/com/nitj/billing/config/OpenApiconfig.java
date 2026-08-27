package com.nitj.billing.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "Multi-Tenant B2B Subscription & Billing Engine API",
                version = "1.0.0",
                description = "Production-grade backend billing infrastructure supporting multi-tenancy, metered usage tracking, idempotency, and automated cron cycles.",
                contact = @Contact(
                        name = "Engineering Team",
                        email = "support@billing-engine.local"
                )
        )
)
public class OpenApiconfig {
}
