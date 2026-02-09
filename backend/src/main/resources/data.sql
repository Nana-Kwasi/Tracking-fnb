-- Admin user f8877557
INSERT INTO users (f_number, role, is_active, created_at, updated_at)
VALUES ('f8877557', 'ADMIN', true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
ON CONFLICT (f_number) DO UPDATE SET role = 'ADMIN', is_active = true;
