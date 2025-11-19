-- OpenShop Monolithic Database Initialization Script
-- This script consolidates schemas from 8 separate microservice databases into one

-- =============================================================================
-- NOTE: With spring.jpa.hibernate.ddl-auto=update, Hibernate will create tables
-- automatically. This script is for reference and manual migrations if needed.
-- =============================================================================

-- Create database (only if running script manually, Docker will create it)
-- CREATE DATABASE openshopdb;

-- Connect to the database
\c openshopdb;

-- =============================================================================
-- USER SERVICE TABLES
-- =============================================================================

-- Users table
CREATE TABLE IF NOT EXISTS users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(50) UNIQUE NOT NULL,
    email VARCHAR(100) UNIQUE NOT NULL,
    password VARCHAR(255) NOT NULL,
    first_name VARCHAR(50),
    last_name VARCHAR(50),
    phone_number VARCHAR(20),
    address TEXT,
    role VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER',
    is_active BOOLEAN DEFAULT true,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_users_username ON users(username);
CREATE INDEX IF NOT EXISTS idx_users_email ON users(email);
CREATE INDEX IF NOT EXISTS idx_users_role ON users(role);

-- =============================================================================
-- PRODUCT SERVICE TABLES
-- =============================================================================

-- Categories table
CREATE TABLE IF NOT EXISTS categories (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    description TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Products table
CREATE TABLE IF NOT EXISTS products (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    description TEXT,
    price DECIMAL(10,2) NOT NULL,
    category_id BIGINT REFERENCES categories(id),
    seller_id BIGINT REFERENCES users(id),
    image_url VARCHAR(500),
    is_active BOOLEAN DEFAULT true,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_products_category ON products(category_id);
CREATE INDEX IF NOT EXISTS idx_products_seller ON products(seller_id);
CREATE INDEX IF NOT EXISTS idx_products_active ON products(is_active);

-- =============================================================================
-- INVENTORY SERVICE TABLES
-- =============================================================================

-- Inventory table
CREATE TABLE IF NOT EXISTS inventory (
    id BIGSERIAL PRIMARY KEY,
    product_id BIGINT UNIQUE REFERENCES products(id),
    quantity INTEGER NOT NULL DEFAULT 0,
    reserved_quantity INTEGER NOT NULL DEFAULT 0,
    available_quantity INTEGER GENERATED ALWAYS AS (quantity - reserved_quantity) STORED,
    last_updated TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_inventory_product ON inventory(product_id);

-- =============================================================================
-- CART SERVICE TABLES
-- =============================================================================

-- Carts table
CREATE TABLE IF NOT EXISTS carts (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT UNIQUE REFERENCES users(id),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Cart items table
CREATE TABLE IF NOT EXISTS cart_items (
    id BIGSERIAL PRIMARY KEY,
    cart_id BIGINT REFERENCES carts(id) ON DELETE CASCADE,
    product_id BIGINT REFERENCES products(id),
    quantity INTEGER NOT NULL DEFAULT 1,
    price DECIMAL(10,2) NOT NULL,
    added_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_cart_items_cart ON cart_items(cart_id);
CREATE INDEX IF NOT EXISTS idx_cart_items_product ON cart_items(product_id);

-- =============================================================================
-- ORDER SERVICE TABLES
-- =============================================================================

-- Orders table
CREATE TABLE IF NOT EXISTS orders (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT REFERENCES users(id),
    order_number VARCHAR(50) UNIQUE NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'PENDING',
    total_amount DECIMAL(10,2) NOT NULL,
    shipping_address TEXT NOT NULL,
    payment_method VARCHAR(50),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Order items table
CREATE TABLE IF NOT EXISTS order_items (
    id BIGSERIAL PRIMARY KEY,
    order_id BIGINT REFERENCES orders(id) ON DELETE CASCADE,
    product_id BIGINT REFERENCES products(id),
    product_name VARCHAR(255) NOT NULL,
    quantity INTEGER NOT NULL,
    price DECIMAL(10,2) NOT NULL,
    subtotal DECIMAL(10,2) NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_orders_user ON orders(user_id);
CREATE INDEX IF NOT EXISTS idx_orders_status ON orders(status);
CREATE INDEX IF NOT EXISTS idx_orders_number ON orders(order_number);
CREATE INDEX IF NOT EXISTS idx_order_items_order ON order_items(order_id);

-- =============================================================================
-- PAYMENT SERVICE TABLES
-- =============================================================================

-- Payments table
CREATE TABLE IF NOT EXISTS payments (
    id BIGSERIAL PRIMARY KEY,
    order_id BIGINT UNIQUE REFERENCES orders(id),
    payment_method VARCHAR(50) NOT NULL,
    amount DECIMAL(10,2) NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'PENDING',
    transaction_id VARCHAR(100) UNIQUE,
    payment_date TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Payment transactions table
CREATE TABLE IF NOT EXISTS payment_transactions (
    id BIGSERIAL PRIMARY KEY,
    payment_id BIGINT REFERENCES payments(id),
    transaction_type VARCHAR(50) NOT NULL,
    amount DECIMAL(10,2) NOT NULL,
    status VARCHAR(50) NOT NULL,
    message TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_payments_order ON payments(order_id);
CREATE INDEX IF NOT EXISTS idx_payments_status ON payments(status);
CREATE INDEX IF NOT EXISTS idx_payment_transactions_payment ON payment_transactions(payment_id);

-- =============================================================================
-- SHIPPING SERVICE TABLES
-- =============================================================================

-- Shipments table
CREATE TABLE IF NOT EXISTS shipments (
    id BIGSERIAL PRIMARY KEY,
    order_id BIGINT UNIQUE REFERENCES orders(id),
    tracking_number VARCHAR(100) UNIQUE,
    carrier VARCHAR(100),
    status VARCHAR(50) NOT NULL DEFAULT 'PENDING',
    shipped_date TIMESTAMP,
    estimated_delivery TIMESTAMP,
    actual_delivery TIMESTAMP,
    shipping_address TEXT NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_shipments_order ON shipments(order_id);
CREATE INDEX IF NOT EXISTS idx_shipments_tracking ON shipments(tracking_number);
CREATE INDEX IF NOT EXISTS idx_shipments_status ON shipments(status);

-- =============================================================================
-- NOTIFICATION SERVICE TABLES
-- =============================================================================

-- Notifications table
CREATE TABLE IF NOT EXISTS notifications (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT REFERENCES users(id),
    type VARCHAR(50) NOT NULL,
    title VARCHAR(255) NOT NULL,
    message TEXT NOT NULL,
    is_read BOOLEAN DEFAULT false,
    related_entity_type VARCHAR(50),
    related_entity_id BIGINT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_notifications_user ON notifications(user_id);
CREATE INDEX IF NOT EXISTS idx_notifications_read ON notifications(is_read);
CREATE INDEX IF NOT EXISTS idx_notifications_created ON notifications(created_at);

-- =============================================================================
-- INITIAL DATA (Optional)
-- =============================================================================

-- Insert default admin user (password: admin123 - BCrypt hashed)
-- Note: This is for development only. Change in production!
INSERT INTO users (username, email, password, first_name, last_name, role)
VALUES ('admin', 'admin@openshop.com', '$2a$10$N.zmdr9D7OqT5mkT8I2gNOcpr8RBnNPdALj3NiOFMXzRJwl0aeV0m', 'Admin', 'User', 'ADMIN')
ON CONFLICT (username) DO NOTHING;

-- Insert sample categories
INSERT INTO categories (name, description)
VALUES 
    ('Electronics', 'Electronic devices and accessories'),
    ('Clothing', 'Fashion and apparel'),
    ('Books', 'Books and magazines'),
    ('Home & Garden', 'Home improvement and gardening')
ON CONFLICT DO NOTHING;

-- =============================================================================
-- DATA MIGRATION SCRIPT (When migrating from microservices)
-- =============================================================================

-- Uncomment and modify these when migrating from existing microservices databases:

/*
-- Migrate Users from userdb
INSERT INTO openshopdb.users 
SELECT * FROM userdb.users 
ON CONFLICT (id) DO NOTHING;

-- Migrate Products from productdb
INSERT INTO openshopdb.products 
SELECT * FROM productdb.products 
ON CONFLICT (id) DO NOTHING;

-- Migrate Categories from productdb
INSERT INTO openshopdb.categories 
SELECT * FROM productdb.categories 
ON CONFLICT (id) DO NOTHING;

-- Migrate Inventory from inventorydb
INSERT INTO openshopdb.inventory 
SELECT * FROM inventorydb.inventory 
ON CONFLICT (id) DO NOTHING;

-- Migrate Carts from cartdb
INSERT INTO openshopdb.carts 
SELECT * FROM cartdb.carts 
ON CONFLICT (id) DO NOTHING;

-- Migrate Cart Items from cartdb
INSERT INTO openshopdb.cart_items 
SELECT * FROM cartdb.cart_items 
ON CONFLICT (id) DO NOTHING;

-- Migrate Orders from orderdb (excluding saga-related tables)
INSERT INTO openshopdb.orders 
SELECT * FROM orderdb.orders 
ON CONFLICT (id) DO NOTHING;

-- Migrate Order Items from orderdb
INSERT INTO openshopdb.order_items 
SELECT * FROM orderdb.order_items 
ON CONFLICT (id) DO NOTHING;

-- Migrate Payments from paymentdb
INSERT INTO openshopdb.payments 
SELECT * FROM paymentdb.payments 
ON CONFLICT (id) DO NOTHING;

-- Migrate Shipments from shippingdb
INSERT INTO openshopdb.shipments 
SELECT * FROM shippingdb.shipments 
ON CONFLICT (id) DO NOTHING;

-- Migrate Notifications from notificationdb
INSERT INTO openshopdb.notifications 
SELECT * FROM notificationdb.notifications 
ON CONFLICT (id) DO NOTHING;

-- Update sequences to avoid conflicts
SELECT setval('users_id_seq', (SELECT MAX(id) FROM users));
SELECT setval('products_id_seq', (SELECT MAX(id) FROM products));
SELECT setval('orders_id_seq', (SELECT MAX(id) FROM orders));
-- Add more sequence updates as needed
*/

-- =============================================================================
-- END OF SCRIPT
-- =============================================================================
