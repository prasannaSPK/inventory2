-- Demo seed data. All demo users share the password: Password123!
-- (BCrypt hash, cost 10). NEVER use these credentials outside local/demo environments.

INSERT INTO app_users (email, password_hash, full_name, role) VALUES
    ('admin@shop.test', '$2b$10$Ro6dRcUg2qJQGDC2x61bdeXj8c2L.MydGAFM/V4lePE5VteonMRDa', 'Store Admin', 'ADMIN'),
    ('alice@shop.test', '$2b$10$Ro6dRcUg2qJQGDC2x61bdeXj8c2L.MydGAFM/V4lePE5VteonMRDa', 'Alice Customer', 'CUSTOMER'),
    ('bob@shop.test',   '$2b$10$Ro6dRcUg2qJQGDC2x61bdeXj8c2L.MydGAFM/V4lePE5VteonMRDa', 'Bob Customer', 'CUSTOMER');

INSERT INTO products (sku, name, description, price, stock) VALUES
    ('DEMO-LAST-ONE', 'Limited Edition Mechanical Keyboard', 'Only one left in the warehouse - used for the race-condition demo.', 249.00, 1),
    ('MOUSE-001',     'Ergonomic Wireless Mouse', 'Silent clicks, 70-day battery.', 39.99, 120),
    ('MON-27-4K',     '27" 4K Monitor', 'IPS panel, USB-C 90W power delivery.', 379.00, 25),
    ('HUB-USB-C',     'USB-C Docking Hub', '11-in-1 dock with dual HDMI.', 89.50, 60),
    ('CHAIR-ERGO',    'Ergonomic Office Chair', 'Adjustable lumbar support.', 459.00, 8),
    ('DESK-LAMP',     'LED Desk Lamp', 'Dimmable, color temperature control.', 29.00, 200),
    ('HEADSET-NC',    'Noise-Cancelling Headset', 'Over-ear, 30h battery.', 199.00, 15),
    ('WEBCAM-HD',     '1080p Webcam', 'Auto-focus with privacy shutter.', 59.00, 0);
