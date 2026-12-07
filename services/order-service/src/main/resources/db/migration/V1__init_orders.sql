CREATE TABLE orders (
    id               UUID PRIMARY KEY,
    buyer_sub        VARCHAR(255) NOT NULL,
    status           VARCHAR(30) NOT NULL,
    total_amount     NUMERIC(12, 2) NOT NULL,
    currency         VARCHAR(10) NOT NULL,
    shipping_address VARCHAR(500) NOT NULL,
    recipient_name   VARCHAR(255) NOT NULL,
    recipient_phone  VARCHAR(50) NOT NULL,
    payment_method   VARCHAR(30) NOT NULL,
    idempotency_key  VARCHAR(255),
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_orders_buyer_idempotency UNIQUE (buyer_sub, idempotency_key)
);

CREATE TABLE order_items (
    id             UUID PRIMARY KEY,
    order_id       UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    product_id     UUID NOT NULL,
    seller_sub     VARCHAR(255) NOT NULL,
    title_snapshot VARCHAR(500) NOT NULL,
    price_snapshot NUMERIC(12, 2) NOT NULL,
    quantity       INT NOT NULL,
    line_total     NUMERIC(12, 2) NOT NULL
);

CREATE INDEX idx_orders_buyer ON orders(buyer_sub);
CREATE INDEX idx_order_items_order ON order_items(order_id);
CREATE INDEX idx_order_items_seller ON order_items(seller_sub);
