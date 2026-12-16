-- Module 03: Master catalog (NEW / REFURBISHED only; USED is never customer-sellable).

CREATE TABLE catalog_products (
    id             UUID PRIMARY KEY,
    sku            VARCHAR(64) NOT NULL UNIQUE,
    name           VARCHAR(200) NOT NULL,
    brand          VARCHAR(100) NOT NULL,
    category       VARCHAR(100) NOT NULL,
    description    TEXT NOT NULL,
    product_type   VARCHAR(20) NOT NULL CHECK (product_type IN ('NEW', 'REFURBISHED')),
    price          NUMERIC(12,2) NOT NULL CHECK (price >= 0),
    currency       VARCHAR(3) NOT NULL DEFAULT 'INR',
    stock_quantity INT NOT NULL DEFAULT 0 CHECK (stock_quantity >= 0),
    image_url      TEXT,
    specs          TEXT,
    status         VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'INACTIVE')),
    featured       BOOLEAN NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_catalog_products_status ON catalog_products (status, product_type);
CREATE INDEX idx_catalog_products_category ON catalog_products (category);
CREATE INDEX idx_catalog_products_brand ON catalog_products (brand);

INSERT INTO catalog_products
    (id, sku, name, brand, category, description, product_type, price, stock_quantity, specs, featured)
VALUES
    ('30000000-0000-0000-0000-000000000001', 'RC-PH-IP15-128', 'iPhone 15 128GB', 'Apple', 'Smartphones',
     '6.1-inch Super Retina XDR display, A16 Bionic chip, 48MP Main camera and USB-C. Dual SIM (nano-SIM and eSIM).',
     'NEW', 69900.00, 12, 'Display: 6.1" OLED|Storage: 128GB|Camera: 48MP + 12MP|Battery: All-day', TRUE),
    ('30000000-0000-0000-0000-000000000002', 'RC-PH-SS24-256', 'Galaxy S24 256GB', 'Samsung', 'Smartphones',
     'Compact flagship with Galaxy AI, 120Hz Dynamic AMOLED 2X display, 50MP camera and 7 years of OS updates.',
     'NEW', 64999.00, 10, 'Display: 6.2" AMOLED|Storage: 256GB|Camera: 50MP + 12MP|Battery: 4000mAh', TRUE),
    ('30000000-0000-0000-0000-000000000003', 'RC-PH-ONEPLUS12R', 'OnePlus 12R 256GB', 'OnePlus', 'Smartphones',
     'Snapdragon 8 Gen 2, 120Hz ProXDR display with 5500mAh battery and 100W SUPERVOOC charging.',
     'REFURBISHED', 34999.00, 8, 'Display: 6.78" AMOLED|Storage: 256GB|Camera: 50MP|Grade: A', TRUE),
    ('30000000-0000-0000-0000-000000000004', 'RC-LP-MBA-M2', 'MacBook Air 13 M2 8GB/256GB', 'Apple', 'Laptops',
     'Fanless 13.6-inch Liquid Retina laptop with Apple M2 chip, MagSafe charging and up to 18 hours battery life.',
     'NEW', 94900.00, 6, 'Chip: Apple M2|RAM: 8GB|Storage: 256GB SSD|Display: 13.6"', TRUE),
    ('30000000-0000-0000-0000-000000000005', 'RC-LP-THINKPAD-E14', 'ThinkPad E14 Gen 5', 'Lenovo', 'Laptops',
     'Business-ready 14-inch laptop with AMD Ryzen 5, 16GB RAM, 512GB SSD and MIL-STD durability.',
     'REFURBISHED', 42990.00, 5, 'CPU: Ryzen 5|RAM: 16GB|Storage: 512GB SSD|Grade: A', FALSE),
    ('30000000-0000-0000-0000-000000000006', 'RC-TB-IPADAIR-64', 'iPad Air 11-inch 64GB', 'Apple', 'Tablets',
     '11-inch Liquid Retina display powered by the M2 chip, with Apple Pencil Pro support and all-day battery.',
     'NEW', 54900.00, 7, 'Display: 11" Liquid Retina|Chip: M2|Storage: 64GB|Connectivity: Wi-Fi', FALSE),
    ('30000000-0000-0000-0000-000000000007', 'RC-AU-SONY-WH5', 'Sony WH-1000XM5 Headphones', 'Sony', 'Audio',
     'Industry-leading noise cancellation with 30-hour battery life, multipoint connection and crystal-clear calls.',
     'NEW', 26990.00, 15, 'Type: Over-ear|Battery: 30h|ANC: Yes|Connectivity: Bluetooth 5.2', FALSE),
    ('30000000-0000-0000-0000-000000000008', 'RC-WT-GALAXY-W6', 'Galaxy Watch 6 44mm', 'Samsung', 'Smartwatches',
     'Sleek 44mm smartwatch with sleep coaching, body composition analysis and advanced fitness tracking.',
     'REFURBISHED', 15999.00, 9, 'Display: 1.5" AMOLED|Battery: 425mAh|Grade: A', FALSE);
