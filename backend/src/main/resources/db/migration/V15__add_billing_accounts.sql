CREATE TABLE billing_accounts (
    user_id BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    stripe_customer_id VARCHAR(100) NOT NULL UNIQUE,
    plan VARCHAR(20) NOT NULL,
    subscription_status VARCHAR(30) NOT NULL,
    access_until TIMESTAMPTZ,
    checkout_session_id VARCHAR(150),
    checkout_price_id VARCHAR(100)
);
