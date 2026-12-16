-- Module 06: Pricing breakdown on orders, fulfillment shipments, partial cancellation and GST invoice documents.

ALTER TABLE orders
    ADD COLUMN IF NOT EXISTS discount_amount NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (discount_amount >= 0),
    ADD COLUMN IF NOT EXISTS coupon_discount_amount NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (coupon_discount_amount >= 0),
    ADD COLUMN IF NOT EXISTS tax_amount NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (tax_amount >= 0),
    ADD COLUMN IF NOT EXISTS cgst_amount NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (cgst_amount >= 0),
    ADD COLUMN IF NOT EXISTS sgst_amount NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (sgst_amount >= 0),
    ADD COLUMN IF NOT EXISTS igst_amount NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (igst_amount >= 0),
    ADD COLUMN IF NOT EXISTS coupon_code VARCHAR(40),
    ADD COLUMN IF NOT EXISTS fulfillment_mode VARCHAR(20) NOT NULL DEFAULT 'DELIVERY',
    ADD COLUMN IF NOT EXISTS store_id UUID;

ALTER TABLE order_items
    ADD COLUMN IF NOT EXISTS hsn_sac VARCHAR(20),
    ADD COLUMN IF NOT EXISTS gst_rate NUMERIC(5, 2);

CREATE SEQUENCE IF NOT EXISTS gst_invoice_number_seq START 1;
CREATE SEQUENCE IF NOT EXISTS gst_credit_note_number_seq START 1;
CREATE SEQUENCE IF NOT EXISTS gst_debit_note_number_seq START 1;

CREATE TABLE IF NOT EXISTS order_shipments (
    id                  UUID PRIMARY KEY,
    shipment_reference  VARCHAR(50)    NOT NULL UNIQUE,
    order_id            UUID           NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    store_id            UUID,
    fulfillment_type    VARCHAR(20)    NOT NULL CHECK (fulfillment_type IN ('DELIVERY', 'PICKUP')),
    status              VARCHAR(20)    NOT NULL CHECK (status IN ('PENDING', 'READY_FOR_PICKUP', 'PICKED_UP', 'DISPATCHED', 'IN_TRANSIT', 'DELIVERED', 'CANCELLED')),
    courier_provider    VARCHAR(100),
    tracking_number     VARCHAR(120),
    shipping_fee        NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (shipping_fee >= 0),
    subsidy_amount      NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (subsidy_amount >= 0),
    tracking_url        TEXT,
    manual_tracking_note TEXT,
    shipped_at          TIMESTAMPTZ,
    delivered_at        TIMESTAMPTZ,
    created_at          TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_order_shipments_order ON order_shipments (order_id, created_at);

CREATE TABLE IF NOT EXISTS order_shipment_items (
    id              UUID PRIMARY KEY,
    shipment_id     UUID NOT NULL REFERENCES order_shipments (id) ON DELETE CASCADE,
    order_item_id   UUID NOT NULL REFERENCES order_items (id) ON DELETE CASCADE,
    product_id      UUID NOT NULL,
    quantity        INT  NOT NULL CHECK (quantity > 0)
);

CREATE INDEX IF NOT EXISTS idx_order_shipment_items_shipment ON order_shipment_items (shipment_id);

CREATE TABLE IF NOT EXISTS order_cancellations (
    id                    UUID PRIMARY KEY,
    cancellation_reference VARCHAR(50) NOT NULL UNIQUE,
    order_id              UUID           NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    cancellation_type     VARCHAR(20)    NOT NULL CHECK (cancellation_type IN ('PARTIAL', 'FULL')),
    reason                TEXT           NOT NULL,
    refund_amount         NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (refund_amount >= 0),
    status                VARCHAR(20)    NOT NULL CHECK (status IN ('COMPLETED', 'REFUND_PENDING', 'REFUNDED')),
    created_by            UUID,
    created_at            TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS order_cancellation_items (
    id              UUID PRIMARY KEY,
    cancellation_id UUID           NOT NULL REFERENCES order_cancellations (id) ON DELETE CASCADE,
    order_item_id   UUID           NOT NULL REFERENCES order_items (id) ON DELETE CASCADE,
    quantity        INT            NOT NULL CHECK (quantity > 0),
    amount          NUMERIC(12, 2) NOT NULL CHECK (amount >= 0)
);

CREATE TABLE IF NOT EXISTS gst_invoices (
    id                   UUID PRIMARY KEY,
    invoice_number       VARCHAR(60)  NOT NULL UNIQUE,
    order_id             UUID         NOT NULL REFERENCES orders (id),
    order_number         VARCHAR(40)  NOT NULL,
    user_id              UUID         NOT NULL,
    invoice_date         DATE         NOT NULL,
    status               VARCHAR(20)  NOT NULL DEFAULT 'ISSUED' CHECK (status IN ('ISSUED', 'CANCELLED')),
    legal_business_name  VARCHAR(200) NOT NULL,
    business_address     TEXT         NOT NULL,
    gstin                VARCHAR(20)  NOT NULL,
    seller_state         VARCHAR(100) NOT NULL,
    buyer_name           VARCHAR(150) NOT NULL,
    buyer_phone          VARCHAR(30),
    delivery_line1       VARCHAR(255),
    delivery_line2       VARCHAR(255),
    delivery_city        VARCHAR(100),
    delivery_state       VARCHAR(100),
    delivery_pincode     VARCHAR(20),
    subtotal             NUMERIC(12, 2) NOT NULL,
    discount_amount      NUMERIC(12, 2) NOT NULL DEFAULT 0,
    taxable_value        NUMERIC(12, 2) NOT NULL,
    cgst_amount          NUMERIC(12, 2) NOT NULL DEFAULT 0,
    sgst_amount          NUMERIC(12, 2) NOT NULL DEFAULT 0,
    igst_amount          NUMERIC(12, 2) NOT NULL DEFAULT 0,
    shipping_fee         NUMERIC(12, 2) NOT NULL DEFAULT 0,
    final_payable        NUMERIC(12, 2) NOT NULL,
    currency             VARCHAR(3)   NOT NULL DEFAULT 'INR',
    issued_by            UUID,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    cancelled_at         TIMESTAMPTZ,
    cancellation_reason  TEXT,
    CONSTRAINT uq_gst_invoice_order UNIQUE (order_id)
);

CREATE TABLE IF NOT EXISTS gst_invoice_items (
    id              UUID PRIMARY KEY,
    invoice_id      UUID           NOT NULL REFERENCES gst_invoices (id) ON DELETE CASCADE,
    product_id      UUID           NOT NULL,
    sku             VARCHAR(64)    NOT NULL,
    name            VARCHAR(200)   NOT NULL,
    hsn_sac         VARCHAR(20)    NOT NULL,
    quantity        INT            NOT NULL CHECK (quantity > 0),
    unit_price      NUMERIC(12, 2) NOT NULL,
    discount_amount NUMERIC(12, 2) NOT NULL DEFAULT 0,
    taxable_value   NUMERIC(12, 2) NOT NULL,
    gst_rate        NUMERIC(5, 2)  NOT NULL,
    cgst_amount     NUMERIC(12, 2) NOT NULL DEFAULT 0,
    sgst_amount     NUMERIC(12, 2) NOT NULL DEFAULT 0,
    igst_amount     NUMERIC(12, 2) NOT NULL DEFAULT 0,
    line_total      NUMERIC(12, 2) NOT NULL
);

CREATE TABLE IF NOT EXISTS gst_credit_notes (
    id                  UUID PRIMARY KEY,
    credit_note_number  VARCHAR(60)    NOT NULL UNIQUE,
    invoice_id          UUID           NOT NULL REFERENCES gst_invoices (id),
    order_id            UUID           NOT NULL,
    amount              NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    cgst_amount         NUMERIC(12, 2) NOT NULL DEFAULT 0,
    sgst_amount         NUMERIC(12, 2) NOT NULL DEFAULT 0,
    igst_amount         NUMERIC(12, 2) NOT NULL DEFAULT 0,
    reason              TEXT           NOT NULL,
    issued_by           UUID,
    created_at          TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS gst_debit_notes (
    id                  UUID PRIMARY KEY,
    debit_note_number   VARCHAR(60)    NOT NULL UNIQUE,
    invoice_id          UUID           NOT NULL REFERENCES gst_invoices (id),
    order_id            UUID           NOT NULL,
    amount              NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    reason              TEXT           NOT NULL,
    issued_by           UUID,
    created_at          TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE OR REPLACE FUNCTION revocart_gst_invoice_immutable() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'Issued GST invoices are immutable; use credit/debit notes or cancellation records.';
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_gst_invoice_immutable ON gst_invoices;
CREATE TRIGGER trg_gst_invoice_immutable
    BEFORE UPDATE OF invoice_number, order_id, user_id, invoice_date, legal_business_name, business_address,
        gstin, seller_state, buyer_name, buyer_phone, delivery_line1, delivery_line2, delivery_city,
        delivery_state, delivery_pincode, subtotal, discount_amount, taxable_value, cgst_amount, sgst_amount,
        igst_amount, shipping_fee, final_payable, currency ON gst_invoices
    FOR EACH ROW EXECUTE FUNCTION revocart_gst_invoice_immutable();

DROP TRIGGER IF EXISTS trg_gst_invoice_no_delete ON gst_invoices;
CREATE TRIGGER trg_gst_invoice_no_delete
    BEFORE DELETE ON gst_invoices
    FOR EACH ROW EXECUTE FUNCTION revocart_gst_invoice_immutable();
