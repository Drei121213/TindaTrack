-- TindaTrack database schema (H2, MySQL compatibility mode)
-- Source: RTM Part D, (D.3) Schema, with money rules from NFR-05.
--
-- Do not put "--" comments at the end of a code line: the app splits this file at
-- semicolons after removing whole comment lines.
--
-- The app runs this file automatically every time it starts. Every statement uses
-- IF NOT EXISTS, so it only creates missing tables and never changes or deletes data.
-- Text columns compare without regard to capital letters (the database is opened with
-- IGNORECASE=TRUE), so "lucky me" and "Lucky Me" count as the same name.

-- Authentication: store password hashes, never plaintext passwords.
CREATE TABLE IF NOT EXISTS users (
    user_id INT NOT NULL AUTO_INCREMENT,
    full_name VARCHAR(100) NOT NULL,
    username VARCHAR(50) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    PRIMARY KEY (user_id),
    CONSTRAINT uq_users_username UNIQUE (username)
);

-- Inventory: expiration_date may be NULL for products without an expiry date.
CREATE TABLE IF NOT EXISTS products (
    product_id INT NOT NULL AUTO_INCREMENT,
    name VARCHAR(150) NOT NULL,
    price DECIMAL(10,2) NOT NULL,
    stock_qty INT NOT NULL DEFAULT 0,
    expiration_date DATE NULL,

    PRIMARY KEY (product_id),
    CONSTRAINT chk_products_price CHECK (price >= 0),
    CONSTRAINT chk_products_stock_qty CHECK (stock_qty >= 0)
);

-- Credit: create customers before the tables that reference them.
CREATE TABLE IF NOT EXISTS customers (
    customer_id INT NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    balance DECIMAL(10,2) NOT NULL DEFAULT 0.00,

    PRIMARY KEY (customer_id),
    CONSTRAINT chk_customers_balance CHECK (balance >= 0)
);

-- Keep the RTM's single items field; do not add an unrequested line-item table.
-- items allows 65,535 characters, matching the old MySQL TEXT limit kept by CreditRules.
CREATE TABLE IF NOT EXISTS credit_transactions (
    transaction_id INT NOT NULL AUTO_INCREMENT,
    customer_id INT NOT NULL,
    items VARCHAR(65535) NOT NULL,
    amount DECIMAL(10,2) NOT NULL,
    transaction_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    PRIMARY KEY (transaction_id),
    CONSTRAINT chk_credit_transactions_amount CHECK (amount > 0),
    CONSTRAINT fk_credit_transactions_customer
        FOREIGN KEY (customer_id) REFERENCES customers (customer_id)
        ON DELETE RESTRICT
        ON UPDATE RESTRICT
);

CREATE TABLE IF NOT EXISTS payments (
    payment_id INT NOT NULL AUTO_INCREMENT,
    customer_id INT NOT NULL,
    amount DECIMAL(10,2) NOT NULL,
    payment_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    PRIMARY KEY (payment_id),
    CONSTRAINT chk_payments_amount CHECK (amount > 0),
    CONSTRAINT fk_payments_customer
        FOREIGN KEY (customer_id) REFERENCES customers (customer_id)
        ON DELETE RESTRICT
        ON UPDATE RESTRICT
);
