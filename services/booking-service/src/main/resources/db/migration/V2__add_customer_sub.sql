ALTER TABLE bookings ADD COLUMN customer_sub VARCHAR(100);
CREATE INDEX idx_bookings_customer_sub ON bookings (customer_sub, created_at DESC, id DESC);
