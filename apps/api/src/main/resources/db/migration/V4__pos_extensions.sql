-- ==============================================================================
-- InfinityHub - POS Customers (Khata), Cash Drawer Movements, Returns & Shift Fields (V4)
-- Compatible with PostgreSQL 16/18 and H2 (PostgreSQL mode)
-- ==============================================================================

ALTER TABLE register_shifts ADD COLUMN IF NOT EXISTS credit_khata_sales NUMERIC(12, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE register_shifts ADD COLUMN IF NOT EXISTS cash_in NUMERIC(12, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE register_shifts ADD COLUMN IF NOT EXISTS cash_out NUMERIC(12, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE register_shifts ADD COLUMN IF NOT EXISTS void_count INTEGER NOT NULL DEFAULT 0;
ALTER TABLE register_shifts ADD COLUMN IF NOT EXISTS no_sale_drawer_pop_count INTEGER NOT NULL DEFAULT 0;
ALTER TABLE register_shifts ADD COLUMN IF NOT EXISTS closed_by VARCHAR(120);

CREATE TABLE pos_customers (
    id              VARCHAR(64) PRIMARY KEY,
    tenant_id       VARCHAR(64) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    name            VARCHAR(120) NOT NULL,
    phone           VARCHAR(40) NOT NULL,
    email           VARCHAR(160),
    address         TEXT,
    gstin           VARCHAR(40),
    state_code      VARCHAR(10) DEFAULT '33',
    credit_limit    NUMERIC(12, 2) NOT NULL DEFAULT 15000.00,
    current_balance NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    total_purchases NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_pos_customers_tenant ON pos_customers(tenant_id);

CREATE TABLE customer_credit_transactions (
    id              VARCHAR(64) PRIMARY KEY,
    tenant_id       VARCHAR(64) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    customer_id     VARCHAR(64) NOT NULL REFERENCES pos_customers(id) ON DELETE CASCADE,
    invoice_id      VARCHAR(64),
    type            VARCHAR(40) NOT NULL CHECK (type IN ('credit_sale', 'payment_received', 'credit_note')),
    amount          NUMERIC(12, 2) NOT NULL,
    balance_after   NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    payment_method  VARCHAR(40),
    reference       VARCHAR(120),
    notes           TEXT,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_cust_credit_tx_tenant ON customer_credit_transactions(tenant_id, created_at DESC);

CREATE TABLE cash_drawer_movements (
    id                  VARCHAR(64) PRIMARY KEY,
    tenant_id           VARCHAR(64) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    shift_id            VARCHAR(64) NOT NULL REFERENCES register_shifts(id) ON DELETE CASCADE,
    cashier_id          VARCHAR(64) NOT NULL,
    cashier_name        VARCHAR(120) NOT NULL,
    movement_type       VARCHAR(40) NOT NULL CHECK (movement_type IN ('float_in', 'cash_in', 'cash_out', 'drawer_pop_no_sale', 'sale_cash', 'refund_cash')),
    amount              NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    reason              TEXT NOT NULL,
    manager_approved_by VARCHAR(120),
    timestamp           TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_drawer_movements_tenant ON cash_drawer_movements(tenant_id, timestamp DESC);

CREATE TABLE pos_returns (
    id                      VARCHAR(64) PRIMARY KEY,
    tenant_id               VARCHAR(64) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    original_invoice_id     VARCHAR(64) NOT NULL,
    original_invoice_number VARCHAR(64) NOT NULL,
    credit_note_number      VARCHAR(64) NOT NULL,
    cashier_id              VARCHAR(64) NOT NULL,
    cashier_name            VARCHAR(120) NOT NULL,
    manager_approved_by     VARCHAR(120),
    returned_items_json     TEXT NOT NULL DEFAULT '[]',
    total_refund_amount     NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    refund_method           VARCHAR(30) NOT NULL CHECK (refund_method IN ('cash', 'upi', 'store_credit')),
    created_at              TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_pos_returns_tenant ON pos_returns(tenant_id, created_at DESC);

INSERT INTO pos_customers (id, tenant_id, name, phone, email, address, gstin, state_code, credit_limit, current_balance, total_purchases)
SELECT 'cust-city-1', 'tenant-city-retail', 'Vikram Electricals', '+91 98450 11223', 'accounts@vikramelectricals.in', '14 SP Road, Bengaluru', '29AABCV1234E1Z5', '29', 25000.00, 3200.00, 14800.00
WHERE NOT EXISTS (SELECT 1 FROM pos_customers WHERE id = 'cust-city-1');

INSERT INTO pos_customers (id, tenant_id, name, phone, email, address, gstin, state_code, credit_limit, current_balance, total_purchases)
SELECT 'cust-abc-1', 'tenant-abc-supermarket', 'Meenakshi Mess', '+91 98402 33445', 'billing@meenakshimess.in', '88 Usman Road, Chennai', NULL, '33', 15000.00, 1450.00, 8950.00
WHERE NOT EXISTS (SELECT 1 FROM pos_customers WHERE id = 'cust-abc-1');
