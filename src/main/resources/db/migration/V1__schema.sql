CREATE TABLE actors (
    id              VARCHAR(36) PRIMARY KEY,
    role            VARCHAR(20) NOT NULL,
    display_name    VARCHAR(120) NOT NULL,
    password_hash   VARCHAR(200) NOT NULL,
    capacity        INT,
    active_orders   INT NOT NULL DEFAULT 0,
    online          BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE orders (
    id                  VARCHAR(36) PRIMARY KEY,
    customer_id         VARCHAR(36) NOT NULL,
    restaurant_id       VARCHAR(36) NOT NULL,
    rider_id            VARCHAR(36),
    status              VARCHAR(20) NOT NULL,
    total               DECIMAL(12, 2) NOT NULL,
    paid                BOOLEAN NOT NULL DEFAULT FALSE,
    restaurant_lat      DOUBLE PRECISION NOT NULL,
    restaurant_lng      DOUBLE PRECISION NOT NULL,
    delivery_lat        DOUBLE PRECISION NOT NULL,
    delivery_lng        DOUBLE PRECISION NOT NULL,
    idempotency_key     VARCHAR(120),
    cancel_reason       VARCHAR(255),
    eta_seconds         INT,
    version             BIGINT NOT NULL DEFAULT 0,
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_orders_customer FOREIGN KEY (customer_id) REFERENCES actors(id),
    CONSTRAINT fk_orders_restaurant FOREIGN KEY (restaurant_id) REFERENCES actors(id),
    CONSTRAINT fk_orders_rider FOREIGN KEY (rider_id) REFERENCES actors(id)
);

CREATE UNIQUE INDEX uk_orders_idempotency ON orders(customer_id, idempotency_key);

CREATE TABLE payment_events (
    id              VARCHAR(120) PRIMARY KEY,
    order_id        VARCHAR(36) NOT NULL,
    amount          DECIMAL(12, 2) NOT NULL,
    processed_at    TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE dispatch_offers (
    id              VARCHAR(36) PRIMARY KEY,
    order_id        VARCHAR(36) NOT NULL,
    rider_id        VARCHAR(36) NOT NULL,
    status          VARCHAR(20) NOT NULL,
    expires_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_offers_order FOREIGN KEY (order_id) REFERENCES orders(id),
    CONSTRAINT fk_offers_rider FOREIGN KEY (rider_id) REFERENCES actors(id)
);

CREATE INDEX idx_offers_rider_status ON dispatch_offers(rider_id, status);
CREATE INDEX idx_offers_order_status ON dispatch_offers(order_id, status);
CREATE INDEX idx_orders_status ON orders(status);
