CREATE TABLE segments (
    id         UUID PRIMARY KEY,
    name       VARCHAR(120) NOT NULL UNIQUE,
    slug       VARCHAR(120) NOT NULL UNIQUE,
    sort_order INT NOT NULL DEFAULT 0
);

CREATE TABLE categories (
    id         UUID PRIMARY KEY,
    segment_id UUID NOT NULL REFERENCES segments(id),
    name       VARCHAR(120) NOT NULL,
    slug       VARCHAR(120) NOT NULL UNIQUE,
    sort_order INT NOT NULL DEFAULT 0
);

CREATE TABLE products (
    id              UUID PRIMARY KEY,
    seller_sub      VARCHAR(128) NOT NULL,
    category_id     UUID NOT NULL REFERENCES categories(id),
    title           VARCHAR(255) NOT NULL,
    slug            VARCHAR(255) NOT NULL UNIQUE,
    description     TEXT,
    price           NUMERIC(12, 2) NOT NULL CHECK (price >= 0),
    currency        VARCHAR(3) NOT NULL DEFAULT 'UAH',
    stock_quantity  INT NOT NULL DEFAULT 0 CHECK (stock_quantity >= 0),
    attributes_json TEXT NOT NULL DEFAULT '{}',
    status          VARCHAR(32) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('DRAFT', 'ACTIVE', 'ARCHIVED')),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE product_media (
    id         UUID PRIMARY KEY,
    product_id UUID NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    s3_key     VARCHAR(512) NOT NULL,
    url        VARCHAR(1024) NOT NULL,
    media_type VARCHAR(16) NOT NULL CHECK (media_type IN ('IMAGE', 'VIDEO')),
    is_main    BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INT NOT NULL DEFAULT 0
);

CREATE INDEX idx_products_category ON products(category_id);
CREATE INDEX idx_products_seller ON products(seller_sub);
CREATE INDEX idx_product_media_product ON product_media(product_id);
