CREATE UNIQUE INDEX IF NOT EXISTS uk_subscription_one_active ON subscriptions (customer_id) WHERE status = 'ACTIVE';
CREATE UNIQUE INDEX IF NOT EXISTS uk_customer_tenant_email ON customers (tenant_id, lower(email));
CREATE UNIQUE INDEX IF NOT EXISTS uk_tenant_company_lower ON tenants (lower(company_name));
CREATE UNIQUE INDEX IF NOT EXISTS uk_invoice_subscription_period ON invoices (subscription_id, period_start);
CREATE INDEX IF NOT EXISTS idx_usage_sub_metric_ts ON usage_events (subscription_id, metric_name, "timestamp");
ALTER TABLE invoices DROP CONSTRAINT IF EXISTS invoices_status_check;
ALTER TABLE invoices ADD CONSTRAINT invoices_status_check CHECK (status IN ('PENDING', 'PAID', 'CANCELLED', 'OVERDUE'));
ALTER TABLE invoice_line_items ALTER COLUMN amount TYPE numeric(12,4);