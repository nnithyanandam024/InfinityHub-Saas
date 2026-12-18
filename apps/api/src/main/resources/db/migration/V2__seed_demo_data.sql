-- ==============================================================================
-- InfinityHub Multi-Tenant SaaS Platform - Seed Demo Data (V2)
-- Password for all demo accounts: password123
-- ==============================================================================

INSERT INTO plans (id, name, tier, monthly_price, max_products_quota, max_users_quota, max_storage_mb, features_json) VALUES
('plan-starter', 'Starter', 'starter', 999.00, 500, 3, 256, '["basic_inventory","barcode_pos"]'),
('plan-professional', 'Professional', 'professional', 2499.00, 5000, 10, 1024, '["multi_unit","purchases","gst_pos","stock_ledger","valuation"]'),
('plan-enterprise', 'Enterprise', 'enterprise', 6999.00, 50000, 100, 10240, '["all_modules","multi_warehouse","api_access","audit_logs"]');

INSERT INTO tenants (id, name, slug, application_id, application_name, plan_id, plan_name, status, owner_name, email, phone, address, active_modules_json, settings_json) VALUES
('tenant-abc-supermarket', 'ABC Supermarket', 'abc-supermarket', 'inventory', 'Inventory Management', 'plan-professional', 'Professional', 'active', 'Rajesh Sharma', 'contact@abcsupermarket.in', '+91 98401 23456', '42 Anna Salai, T. Nagar, Chennai, Tamil Nadu', '["inventory","pos"]', '{"currency":"INR","currencySymbol":"₹","taxRate":5.0}'),
('tenant-city-retail', 'City Retail Hardware', 'city-retail', 'pos', 'Billing & POS', 'plan-professional', 'Professional', 'active', 'Arvind Singhal', 'contact@cityretailtools.com', '+91 98201 55443', '18 MG Road, Bengaluru, Karnataka', '["pos","inventory"]', '{"currency":"INR","currencySymbol":"₹","taxRate":18.0}'),
('tenant-xyz-restaurant', 'XYZ Gourmet Bistro', 'xyz-bistro', 'restaurant', 'Restaurant Ops', 'plan-enterprise', 'Enterprise', 'active', 'Chef Rahul Kapoor', 'hello@xyzbistro.com', '+91 98111 77889', '12 Khan Market, New Delhi', '["restaurant","pos","inventory"]', '{"currency":"INR","currencySymbol":"₹","taxRate":5.0}');

INSERT INTO tenant_module_subscriptions (id, tenant_id, module_id, status) VALUES
('sub-abc-inv', 'tenant-abc-supermarket', 'inventory', 'active'),
('sub-abc-pos', 'tenant-abc-supermarket', 'pos', 'active'),
('sub-city-pos', 'tenant-city-retail', 'pos', 'active'),
('sub-city-inv', 'tenant-city-retail', 'inventory', 'active'),
('sub-xyz-rest', 'tenant-xyz-restaurant', 'restaurant', 'active'),
('sub-xyz-pos', 'tenant-xyz-restaurant', 'pos', 'active');

-- BCrypt hash generated via Spring Security BCryptPasswordEncoder for "password123"
INSERT INTO users (id, tenant_id, scope, name, email, password_hash, role, status) VALUES
('usr-super-admin', NULL, 'platform', 'Vikram Adithya', 'admin@infinityhub.io', '$2a$10$/A7BraZJZ.TfIi5vIPva4.hdHFaX8BmtBD9u7PEZLHuu2T5qr.sKK', 'SUPER_ADMIN', 'active'),
('usr-abc-owner', 'tenant-abc-supermarket', 'tenant', 'Rajesh Sharma', 'rajesh@abcsupermarket.in', '$2a$10$/A7BraZJZ.TfIi5vIPva4.hdHFaX8BmtBD9u7PEZLHuu2T5qr.sKK', 'TENANT_OWNER', 'active'),
('usr-abc-mgr', 'tenant-abc-supermarket', 'tenant', 'Kavitha Ramasamy', 'kavitha@abcsupermarket.in', '$2a$10$/A7BraZJZ.TfIi5vIPva4.hdHFaX8BmtBD9u7PEZLHuu2T5qr.sKK', 'MANAGER', 'active'),
('usr-abc-staff', 'tenant-abc-supermarket', 'tenant', 'Manoj Kumar', 'manoj@abcsupermarket.in', '$2a$10$/A7BraZJZ.TfIi5vIPva4.hdHFaX8BmtBD9u7PEZLHuu2T5qr.sKK', 'STAFF', 'active'),
('usr-city-owner', 'tenant-city-retail', 'tenant', 'Arvind Singhal', 'arvind@cityretailtools.com', '$2a$10$/A7BraZJZ.TfIi5vIPva4.hdHFaX8BmtBD9u7PEZLHuu2T5qr.sKK', 'TENANT_OWNER', 'active'),
('usr-xyz-owner', 'tenant-xyz-restaurant', 'tenant', 'Chef Rahul Kapoor', 'rahul@xyzbistro.com', '$2a$10$/A7BraZJZ.TfIi5vIPva4.hdHFaX8BmtBD9u7PEZLHuu2T5qr.sKK', 'TENANT_OWNER', 'active');

INSERT INTO categories (id, tenant_id, name, description, status) VALUES
('cat-abc-1', 'tenant-abc-supermarket', 'Grains & Staples', 'Rice, flour, and pulses', 'active'),
('cat-abc-2', 'tenant-abc-supermarket', 'Dairy & Beverages', 'Milk, butter, ghee, tea and coffee', 'active'),
('cat-city-1', 'tenant-city-retail', 'Power Tools', 'Drills, grinders and workshop gear', 'active');

INSERT INTO suppliers (id, tenant_id, name, company_name, phone, email, address, tax_number, status) VALUES
('sup-abc-1', 'tenant-abc-supermarket', 'Kaveri Agro Commodities', 'Kaveri Agro Traders Pvt Ltd', '+91 94432 11001', 'orders@kaveriagro.com', 'Trichy, Tamil Nadu', '33AABCK1001M1ZT', 'active'),
('sup-city-1', 'tenant-city-retail', 'Bosch Industrial Supply', 'Bosch Power Tools India', '+91 80 6752 0000', 'b2b@boschtools.in', 'Bengaluru, Karnataka', '29AAACB1234D1Z1', 'active');

INSERT INTO products (id, tenant_id, name, sku, barcode, hsn_code, category_id, category_name, cost_price, selling_price, mrp, tax_rate, stock_quantity, minimum_stock, unit, status, version) VALUES
('prod-abc-1', 'tenant-abc-supermarket', 'Ponni Boiled Rice 25kg', 'PBR-25KG', '890103001001', '1006', 'cat-abc-1', 'Grains & Staples', 1350.00, 1550.00, 1600.00, 5.00, 24, 5, 'pack', 'active', 0),
('prod-abc-2', 'tenant-abc-supermarket', 'Aashirvaad Atta 10kg', 'ATTA-10KG', '890103001002', '1101', 'cat-abc-1', 'Grains & Staples', 410.00, 465.00, 490.00, 5.00, 18, 6, 'pack', 'active', 0),
('prod-abc-3', 'tenant-abc-supermarket', 'Tata Tea Gold 500g', 'TEA-500G', '890103004001', '0902', 'cat-abc-2', 'Dairy & Beverages', 280.00, 325.00, 340.00, 5.00, 30, 8, 'pack', 'active', 0),
('prod-city-1', 'tenant-city-retail', 'Bosch Impact Drill 550W', 'BOSCH-550', '405995200101', '8467', 'cat-city-1', 'Power Tools', 2800.00, 3499.00, 3999.00, 18.00, 12, 3, 'pcs', 'active', 0);

INSERT INTO inventory (id, tenant_id, product_id, warehouse_code, on_hand_quantity, reserved_quantity, reorder_threshold, version) VALUES
('inv-abc-1', 'tenant-abc-supermarket', 'prod-abc-1', 'MAIN', 24, 0, 5, 0),
('inv-abc-2', 'tenant-abc-supermarket', 'prod-abc-2', 'MAIN', 18, 0, 6, 0),
('inv-abc-3', 'tenant-abc-supermarket', 'prod-abc-3', 'MAIN', 30, 0, 8, 0),
('inv-city-1', 'tenant-city-retail', 'prod-city-1', 'MAIN', 12, 0, 3, 0);

INSERT INTO stock_ledger (id, tenant_id, product_id, product_name, movement_type, quantity_change, previous_quantity, new_quantity, reason, reference_id, performed_by_user_id, performed_by_user_name) VALUES
('led-abc-init-1', 'tenant-abc-supermarket', 'prod-abc-1', 'Ponni Boiled Rice 25kg', 'PURCHASE_IN', 24, 0, 24, 'Initial seed inventory', 'SEED-01', 'usr-abc-owner', 'Rajesh Sharma'),
('led-city-init-1', 'tenant-city-retail', 'prod-city-1', 'Bosch Impact Drill 550W', 'PURCHASE_IN', 12, 0, 12, 'Initial seed inventory', 'SEED-02', 'usr-city-owner', 'Arvind Singhal');
