-- Additional demo personas matching Web & Mobile quick-login drawers (compatible with PostgreSQL & H2)
INSERT INTO tenants (id, name, slug, application_id, application_name, plan_id, plan_name, status, owner_name, email, phone, address, active_modules_json, settings_json)
SELECT 'tenant-suspended-mart', 'Metro Daily Mart', 'metro-daily-mart', 'inventory', 'Inventory Management', 'plan-starter', 'Starter', 'suspended', 'Dev Anand', 'owner@suspendedmart.in', '+91 98400 00000', '99 Park Road, Mumbai', '["inventory"]', '{"currency":"INR","currencySymbol":"₹","taxRate":5.0}'
WHERE NOT EXISTS (SELECT 1 FROM tenants WHERE id = 'tenant-suspended-mart');

INSERT INTO users (id, tenant_id, scope, name, email, password_hash, role, status)
SELECT 'usr-city-cashier', 'tenant-city-retail', 'tenant', 'Dinesh Kumar', 'cashier@cityretailtools.com', '$2a$10$/A7BraZJZ.TfIi5vIPva4.hdHFaX8BmtBD9u7PEZLHuu2T5qr.sKK', 'STAFF', 'active'
WHERE NOT EXISTS (SELECT 1 FROM users WHERE id = 'usr-city-cashier');

INSERT INTO users (id, tenant_id, scope, name, email, password_hash, role, status)
SELECT 'usr-xyz-captain', 'tenant-xyz-restaurant', 'tenant', 'Captain Suresh', 'suresh.captain@xyzbistro.com', '$2a$10$/A7BraZJZ.TfIi5vIPva4.hdHFaX8BmtBD9u7PEZLHuu2T5qr.sKK', 'STAFF', 'active'
WHERE NOT EXISTS (SELECT 1 FROM users WHERE id = 'usr-xyz-captain');

INSERT INTO users (id, tenant_id, scope, name, email, password_hash, role, status)
SELECT 'usr-suspended-owner', 'tenant-suspended-mart', 'tenant', 'Dev Anand', 'owner@suspendedmart.in', '$2a$10$/A7BraZJZ.TfIi5vIPva4.hdHFaX8BmtBD9u7PEZLHuu2T5qr.sKK', 'TENANT_OWNER', 'active'
WHERE NOT EXISTS (SELECT 1 FROM users WHERE id = 'usr-suspended-owner');
