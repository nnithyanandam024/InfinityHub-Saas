-- ==============================================================================
-- InfinityHub Multi-Tenant SaaS Platform - PostgreSQL Schema (V1)
-- ==============================================================================

CREATE TABLE plans (
    id                  VARCHAR(64) PRIMARY KEY,
    name                VARCHAR(80) NOT NULL,
    tier                VARCHAR(40) NOT NULL,
    monthly_price       NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    max_products_quota  INTEGER NOT NULL DEFAULT 500,
    max_users_quota     INTEGER NOT NULL DEFAULT 5,
    max_storage_mb      INTEGER NOT NULL DEFAULT 512,
    features_json       TEXT NOT NULL DEFAULT '[]',
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE tenants (
    id                      VARCHAR(64) PRIMARY KEY,
    name                    VARCHAR(150) NOT NULL,
    slug                    VARCHAR(120) NOT NULL UNIQUE,
    logo_url                TEXT,
    application_id          VARCHAR(64) NOT NULL,
    application_name        VARCHAR(120) NOT NULL,
    plan_id                 VARCHAR(64) NOT NULL REFERENCES plans(id),
    plan_name               VARCHAR(80) NOT NULL,
    status                  VARCHAR(30) NOT NULL CHECK (status IN ('active', 'trial', 'suspended', 'expired', 'canceled')),
    owner_name              VARCHAR(120) NOT NULL,
    email                   VARCHAR(160) NOT NULL,
    phone                   VARCHAR(40) NOT NULL,
    address                 TEXT,
    active_modules_json     TEXT NOT NULL DEFAULT '["inventory"]',
    settings_json           TEXT NOT NULL DEFAULT '{}',
    subscription_expires_at TIMESTAMP WITH TIME ZONE,
    created_at              TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE tenant_module_subscriptions (
    id              VARCHAR(64) PRIMARY KEY,
    tenant_id       VARCHAR(64) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    module_id       VARCHAR(64) NOT NULL,
    status          VARCHAR(30) NOT NULL DEFAULT 'active',
    activated_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at      TIMESTAMP WITH TIME ZONE,
    UNIQUE (tenant_id, module_id)
);

CREATE TABLE users (
    id              VARCHAR(64) PRIMARY KEY,
    tenant_id       VARCHAR(64) REFERENCES tenants(id) ON DELETE CASCADE,
    scope           VARCHAR(20) NOT NULL CHECK (scope IN ('platform', 'tenant')),
    name            VARCHAR(120) NOT NULL,
    email           VARCHAR(160) NOT NULL UNIQUE,
    password_hash   VARCHAR(255) NOT NULL,
    role            VARCHAR(30) NOT NULL CHECK (role IN ('SUPER_ADMIN', 'TENANT_OWNER', 'MANAGER', 'STAFF')),
    status          VARCHAR(20) NOT NULL CHECK (status IN ('active', 'inactive', 'invited')),
    avatar_url      TEXT,
    last_login_at   TIMESTAMP WITH TIME ZONE,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_user_scope_tenant CHECK (
        (scope = 'platform' AND role = 'SUPER_ADMIN' AND tenant_id IS NULL) OR
        (scope = 'tenant' AND role IN ('TENANT_OWNER', 'MANAGER', 'STAFF') AND tenant_id IS NOT NULL)
    )
);

CREATE INDEX idx_users_tenant ON users(tenant_id);
CREATE INDEX idx_users_email ON users(email);

CREATE TABLE refresh_tokens (
    id              VARCHAR(64) PRIMARY KEY,
    user_id         VARCHAR(64) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    family_id       VARCHAR(64) NOT NULL,
    token_hash      VARCHAR(128) NOT NULL UNIQUE,
    expires_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked         BOOLEAN NOT NULL DEFAULT FALSE,
    replaced_by_id  VARCHAR(64),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_refresh_tokens_user ON refresh_tokens(user_id);
CREATE INDEX idx_refresh_tokens_family ON refresh_tokens(family_id);

-- ==============================================================================
-- TENANT-SCOPED INVENTORY & SUPPLY CHAIN TABLES
-- ==============================================================================

CREATE TABLE categories (
    id              VARCHAR(64) PRIMARY KEY,
    tenant_id       VARCHAR(64) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    name            VARCHAR(100) NOT NULL,
    description     TEXT,
    status          VARCHAR(20) NOT NULL DEFAULT 'active',
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_categories_tenant ON categories(tenant_id);

CREATE TABLE suppliers (
    id              VARCHAR(64) PRIMARY KEY,
    tenant_id       VARCHAR(64) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    name            VARCHAR(120) NOT NULL,
    company_name    VARCHAR(150) NOT NULL,
    phone           VARCHAR(40) NOT NULL,
    email           VARCHAR(160) NOT NULL,
    address         TEXT,
    tax_number      VARCHAR(60),
    status          VARCHAR(20) NOT NULL DEFAULT 'active',
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_suppliers_tenant ON suppliers(tenant_id);

CREATE TABLE products (
    id                      VARCHAR(64) PRIMARY KEY,
    tenant_id               VARCHAR(64) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    name                    VARCHAR(150) NOT NULL,
    sku                     VARCHAR(60) NOT NULL,
    barcode                 VARCHAR(80) NOT NULL,
    hsn_code                VARCHAR(30),
    category_id             VARCHAR(64) NOT NULL,
    category_name           VARCHAR(100),
    description             TEXT,
    cost_price              NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    selling_price           NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    mrp                     NUMERIC(12, 2),
    tax_rate                NUMERIC(5, 2) NOT NULL DEFAULT 5.00,
    stock_quantity          INTEGER NOT NULL DEFAULT 0,
    minimum_stock           INTEGER NOT NULL DEFAULT 5,
    unit                    VARCHAR(20) NOT NULL DEFAULT 'pcs',
    image_path              TEXT,
    status                  VARCHAR(30) NOT NULL DEFAULT 'active',
    version                 BIGINT NOT NULL DEFAULT 0,
    created_at              TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (tenant_id, sku)
);
CREATE INDEX idx_products_tenant ON products(tenant_id);
CREATE INDEX idx_products_tenant_barcode ON products(tenant_id, barcode);

CREATE TABLE inventory (
    id                  VARCHAR(64) PRIMARY KEY,
    tenant_id           VARCHAR(64) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    product_id          VARCHAR(64) NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    warehouse_code      VARCHAR(40) NOT NULL DEFAULT 'MAIN',
    on_hand_quantity    INTEGER NOT NULL DEFAULT 0,
    reserved_quantity   INTEGER NOT NULL DEFAULT 0,
    reorder_threshold   INTEGER NOT NULL DEFAULT 5,
    version             BIGINT NOT NULL DEFAULT 0,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (tenant_id, product_id, warehouse_code)
);
CREATE INDEX idx_inventory_tenant ON inventory(tenant_id);

CREATE TABLE purchases (
    id              VARCHAR(64) PRIMARY KEY,
    tenant_id       VARCHAR(64) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    invoice_number  VARCHAR(80) NOT NULL,
    supplier_id     VARCHAR(64) NOT NULL,
    supplier_name   VARCHAR(150) NOT NULL,
    purchase_date   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    subtotal        NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    tax             NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    discount        NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    total_amount    NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    status          VARCHAR(30) NOT NULL DEFAULT 'completed',
    notes           TEXT,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_purchases_tenant ON purchases(tenant_id);

CREATE TABLE purchase_items (
    id              VARCHAR(64) PRIMARY KEY,
    tenant_id       VARCHAR(64) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    purchase_id     VARCHAR(64) NOT NULL REFERENCES purchases(id) ON DELETE CASCADE,
    product_id      VARCHAR(64) NOT NULL,
    product_name    VARCHAR(150) NOT NULL,
    sku             VARCHAR(60) NOT NULL,
    quantity        INTEGER NOT NULL,
    unit_cost       NUMERIC(12, 2) NOT NULL,
    total_cost      NUMERIC(12, 2) NOT NULL
);
CREATE INDEX idx_purchase_items_tenant ON purchase_items(tenant_id);

CREATE TABLE stock_ledger (
    id                      VARCHAR(64) PRIMARY KEY,
    tenant_id               VARCHAR(64) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    product_id              VARCHAR(64) NOT NULL,
    product_name            VARCHAR(150) NOT NULL,
    movement_type           VARCHAR(30) NOT NULL CHECK (movement_type IN ('PURCHASE_IN', 'SALE_OUT', 'ADJUSTMENT', 'RETURN')),
    quantity_change         INTEGER NOT NULL,
    previous_quantity       INTEGER NOT NULL,
    new_quantity            INTEGER NOT NULL,
    reason                  TEXT,
    reference_id            VARCHAR(80),
    performed_by_user_id    VARCHAR(64) NOT NULL,
    performed_by_user_name  VARCHAR(120) NOT NULL,
    created_at              TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_stock_ledger_tenant ON stock_ledger(tenant_id, created_at DESC);
CREATE INDEX idx_stock_ledger_product ON stock_ledger(tenant_id, product_id);

-- ==============================================================================
-- TENANT-SCOPED POS, BILLING & SHIFT REGISTERS
-- ==============================================================================

CREATE TABLE register_shifts (
    id                      VARCHAR(64) PRIMARY KEY,
    tenant_id               VARCHAR(64) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    register_id             VARCHAR(64) NOT NULL DEFAULT 'REG-01',
    cashier_id              VARCHAR(64) NOT NULL,
    cashier_name            VARCHAR(120) NOT NULL,
    status                  VARCHAR(20) NOT NULL CHECK (status IN ('open', 'closed')),
    starting_float          NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    cash_sales              NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    upi_sales               NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    card_sales              NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    expected_cash_in_drawer NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    actual_cash_counted     NUMERIC(12, 2),
    cash_variance           NUMERIC(12, 2),
    total_transactions      INTEGER NOT NULL DEFAULT 0,
    notes                   TEXT,
    start_time              TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    end_time                TIMESTAMP WITH TIME ZONE
);
CREATE INDEX idx_shifts_tenant ON register_shifts(tenant_id);

CREATE TABLE orders (
    id                  VARCHAR(64) PRIMARY KEY,
    tenant_id           VARCHAR(64) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    client_uuid         VARCHAR(64) NOT NULL,
    order_number        VARCHAR(64) NOT NULL,
    invoice_number      VARCHAR(64) NOT NULL,
    shift_id            VARCHAR(64) REFERENCES register_shifts(id),
    cashier_id          VARCHAR(64) NOT NULL,
    cashier_name        VARCHAR(120) NOT NULL,
    customer_name       VARCHAR(120),
    customer_phone      VARCHAR(40),
    subtotal            NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    total_discount      NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    taxable_amount      NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    total_cgst          NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    total_sgst          NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    total_tax           NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    rounding_adjustment NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    grand_total         NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    tendered_amount     NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    change_due          NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    order_status        VARCHAR(30) NOT NULL DEFAULT 'completed',
    notes               TEXT,
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (tenant_id, client_uuid)
);
CREATE INDEX idx_orders_tenant ON orders(tenant_id, created_at DESC);

CREATE TABLE order_items (
    id              VARCHAR(64) PRIMARY KEY,
    tenant_id       VARCHAR(64) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    order_id        VARCHAR(64) NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    product_id      VARCHAR(64) NOT NULL,
    product_name    VARCHAR(150) NOT NULL,
    sku             VARCHAR(60) NOT NULL,
    unit_price      NUMERIC(12, 2) NOT NULL,
    quantity        INTEGER NOT NULL,
    discount_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    tax_rate        NUMERIC(5, 2) NOT NULL DEFAULT 5.00,
    tax_amount      NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    line_total      NUMERIC(12, 2) NOT NULL
);
CREATE INDEX idx_order_items_tenant ON order_items(tenant_id);

CREATE TABLE payments (
    id                  VARCHAR(64) PRIMARY KEY,
    tenant_id           VARCHAR(64) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    order_id            VARCHAR(64) NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    payment_method      VARCHAR(30) NOT NULL CHECK (payment_method IN ('CASH', 'UPI', 'CARD', 'CUSTOMER_CREDIT')),
    amount              NUMERIC(12, 2) NOT NULL,
    reference_number    VARCHAR(80),
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_payments_tenant ON payments(tenant_id);

CREATE TABLE invoices (
    id              VARCHAR(64) PRIMARY KEY,
    tenant_id       VARCHAR(64) NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    order_id        VARCHAR(64) NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    client_uuid     VARCHAR(64) NOT NULL,
    invoice_number  VARCHAR(64) NOT NULL,
    grand_total     NUMERIC(12, 2) NOT NULL,
    status          VARCHAR(30) NOT NULL DEFAULT 'paid',
    signature_hash  VARCHAR(128),
    issued_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (tenant_id, client_uuid)
);
CREATE INDEX idx_invoices_tenant ON invoices(tenant_id, issued_at DESC);
