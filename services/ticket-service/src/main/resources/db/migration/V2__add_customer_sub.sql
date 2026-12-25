ALTER TABLE tickets ADD COLUMN customer_sub VARCHAR(100);
CREATE INDEX idx_tickets_customer_sub ON tickets (customer_sub, issued_at DESC);
