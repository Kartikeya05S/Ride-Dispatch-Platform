-- Seed riders
INSERT INTO riders (id, name, email, phone) VALUES
    ('a1000000-0000-0000-0000-000000000001', 'Alice Johnson', 'alice@example.com', '+1-555-0101'),
    ('a1000000-0000-0000-0000-000000000002', 'Bob Smith', 'bob@example.com', '+1-555-0102'),
    ('a1000000-0000-0000-0000-000000000003', 'Carol Davis', 'carol@example.com', '+1-555-0103'),
    ('a1000000-0000-0000-0000-000000000004', 'David Wilson', 'david@example.com', '+1-555-0104'),
    ('a1000000-0000-0000-0000-000000000005', 'Eve Martinez', 'eve@example.com', '+1-555-0105');

-- Seed drivers (around San Francisco area)
INSERT INTO drivers (id, name, email, phone, vehicle_type, license_plate, latitude, longitude, status) VALUES
    ('d1000000-0000-0000-0000-000000000001', 'Frank Driver', 'frank@driver.com', '+1-555-0201', 'STANDARD', 'ABC-1234', 37.7749, -122.4194, 'ONLINE'),
    ('d1000000-0000-0000-0000-000000000002', 'Grace Driver', 'grace@driver.com', '+1-555-0202', 'STANDARD', 'DEF-5678', 37.7849, -122.4094, 'ONLINE'),
    ('d1000000-0000-0000-0000-000000000003', 'Henry Driver', 'henry@driver.com', '+1-555-0203', 'STANDARD', 'GHI-9012', 37.7649, -122.4294, 'ONLINE'),
    ('d1000000-0000-0000-0000-000000000004', 'Irene Driver', 'irene@driver.com', '+1-555-0204', 'STANDARD', 'JKL-3456', 37.7949, -122.3994, 'ONLINE'),
    ('d1000000-0000-0000-0000-000000000005', 'Jack Driver', 'jack@driver.com', '+1-555-0205', 'STANDARD', 'MNO-7890', 37.7549, -122.4394, 'OFFLINE'),
    ('d1000000-0000-0000-0000-000000000006', 'Karen Driver', 'karen@driver.com', '+1-555-0206', 'STANDARD', 'PQR-1122', 37.7700, -122.4150, 'ONLINE'),
    ('d1000000-0000-0000-0000-000000000007', 'Leo Driver', 'leo@driver.com', '+1-555-0207', 'STANDARD', 'STU-3344', 37.7800, -122.4250, 'ONLINE'),
    ('d1000000-0000-0000-0000-000000000008', 'Maria Driver', 'maria@driver.com', '+1-555-0208', 'STANDARD', 'VWX-5566', 37.7600, -122.4050, 'ONLINE'),
    ('d1000000-0000-0000-0000-000000000009', 'Nick Driver', 'nick@driver.com', '+1-555-0209', 'STANDARD', 'YZA-7788', 37.7850, -122.4350, 'ONLINE'),
    ('d1000000-0000-0000-0000-000000000010', 'Olivia Driver', 'olivia@driver.com', '+1-555-0210', 'STANDARD', 'BCD-9900', 37.7750, -122.4100, 'ONLINE');
