CREATE TABLE users (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(100) NOT NULL, email VARCHAR(254) NOT NULL UNIQUE,
  password_hash VARCHAR(100) NOT NULL, role VARCHAR(20) NOT NULL,
  status VARCHAR(20) NOT NULL, created_at TIMESTAMP(6) NOT NULL, updated_at TIMESTAMP(6) NOT NULL
);
CREATE TABLE admin_access_requests (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  reason VARCHAR(1000) NOT NULL, status VARCHAR(20) NOT NULL,
  token_hash VARCHAR(64) UNIQUE, expires_at TIMESTAMP(6), notified_at TIMESTAMP(6),
  created_at TIMESTAMP(6) NOT NULL, updated_at TIMESTAMP(6) NOT NULL,
  INDEX admin_request_user_status (user_id, status), FOREIGN KEY (user_id) REFERENCES users(id)
);
CREATE TABLE refresh_tokens (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  token_hash VARCHAR(64) NOT NULL UNIQUE, expires_at TIMESTAMP(6) NOT NULL,
  family VARCHAR(36) NOT NULL, revoked BOOLEAN NOT NULL,
  INDEX refresh_family (family), INDEX refresh_expiry (expires_at), FOREIGN KEY (user_id) REFERENCES users(id)
);
CREATE TABLE cars (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  brand VARCHAR(60) NOT NULL, model VARCHAR(80) NOT NULL, manufacture_year INT NOT NULL,
  daily_price DECIMAL(12,2) NOT NULL, category VARCHAR(40) NOT NULL,
  transmission VARCHAR(30) NOT NULL, fuel_type VARCHAR(30) NOT NULL, seats INT NOT NULL,
  location VARCHAR(120) NOT NULL, description VARCHAR(3000) NOT NULL,
  status VARCHAR(20) NOT NULL, created_at TIMESTAMP(6) NOT NULL, updated_at TIMESTAMP(6) NOT NULL,
  INDEX car_status_location (status, location)
);
CREATE TABLE car_images (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  car_id BIGINT NOT NULL, url VARCHAR(600) NOT NULL,
  public_id VARCHAR(200) NOT NULL UNIQUE, mime_type VARCHAR(40) NOT NULL,
  size_bytes BIGINT NOT NULL, is_primary BOOLEAN NOT NULL,
  INDEX image_car (car_id), FOREIGN KEY (car_id) REFERENCES cars(id)
);
CREATE TABLE bookings (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, customer_id BIGINT NOT NULL,
  car_id BIGINT NOT NULL,
  pickup_date DATE NOT NULL, return_date DATE NOT NULL,
  pickup_location VARCHAR(120) NOT NULL, return_location VARCHAR(120) NOT NULL,
  daily_price DECIMAL(12,2) NOT NULL, total DECIMAL(14,2) NOT NULL, currency VARCHAR(3) NOT NULL,
  status VARCHAR(20) NOT NULL, expires_at TIMESTAMP(6) NOT NULL,
  created_at TIMESTAMP(6) NOT NULL, updated_at TIMESTAMP(6) NOT NULL,
  CHECK (return_date > pickup_date),
  INDEX booking_availability (car_id, status, pickup_date, return_date),
  INDEX booking_customer (customer_id, created_at),
  INDEX booking_expiration (status, expires_at),
  FOREIGN KEY (customer_id) REFERENCES users(id), FOREIGN KEY (car_id) REFERENCES cars(id)
);
CREATE TABLE booking_status_history (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  booking_id BIGINT NOT NULL, actor_id BIGINT,
  status VARCHAR(20) NOT NULL, reason VARCHAR(160) NOT NULL, created_at TIMESTAMP(6) NOT NULL,
  FOREIGN KEY (booking_id) REFERENCES bookings(id), FOREIGN KEY (actor_id) REFERENCES users(id)
);
CREATE TABLE payments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  booking_id BIGINT NOT NULL UNIQUE,
  gateway_order_id VARCHAR(80) UNIQUE, gateway_payment_id VARCHAR(80) UNIQUE,
  amount DECIMAL(14,2) NOT NULL, currency VARCHAR(3) NOT NULL, method VARCHAR(30),
  status VARCHAR(20) NOT NULL, paid_at TIMESTAMP(6), refund_id VARCHAR(80) UNIQUE,
  refund_required BOOLEAN NOT NULL, refund_status VARCHAR(20), checked_at TIMESTAMP(6),
  created_at TIMESTAMP(6) NOT NULL, updated_at TIMESTAMP(6) NOT NULL,
  INDEX payment_reconciliation (checked_at, status), FOREIGN KEY (booking_id) REFERENCES bookings(id)
);
CREATE TABLE webhook_events (
  event_id VARCHAR(100) PRIMARY KEY, created_at TIMESTAMP(6) NOT NULL
);
CREATE TABLE audit_log (
  id BIGINT AUTO_INCREMENT PRIMARY KEY, actor VARCHAR(254) NOT NULL,
  action VARCHAR(60) NOT NULL, target_id BIGINT NOT NULL, created_at TIMESTAMP(6) NOT NULL
);
CREATE TABLE bootstrap_lock (
  id INT PRIMARY KEY, consumed BOOLEAN NOT NULL
);
INSERT INTO bootstrap_lock(id, consumed) VALUES (1, FALSE), (2, FALSE);
CREATE TABLE image_deletions (
  public_id VARCHAR(200) PRIMARY KEY, created_at TIMESTAMP(6) NOT NULL
);
