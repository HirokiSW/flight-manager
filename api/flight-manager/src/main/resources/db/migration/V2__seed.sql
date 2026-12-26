-- Seed data required by the app (no admin write endpoints exist for these).
-- No schedules and no users are seeded.

INSERT INTO city (id, name, country, timezone) VALUES
    ('a0000000-0000-0000-0000-000000000001', 'Manila', 'PH', 'Asia/Manila'),
    ('a0000000-0000-0000-0000-000000000002', 'Singapore', 'SG', 'Asia/Singapore');

INSERT INTO flight (id, flight_number, origin_city_id, destination_city_id) VALUES
    ('b0000000-0000-0000-0000-000000000001', 'MA 800',
     'a0000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000002'),
    ('b0000000-0000-0000-0000-000000000002', 'MA 801',
     'a0000000-0000-0000-0000-000000000002', 'a0000000-0000-0000-0000-000000000001');

INSERT INTO cabin_class (id, name) VALUES
    ('c0000000-0000-0000-0000-000000000001', 'ECONOMY'),
    ('c0000000-0000-0000-0000-000000000002', 'BUSINESS');

INSERT INTO additional_item (id, description, unit_price, is_active) VALUES
    ('d0000000-0000-0000-0000-000000000001', 'Additional baggage allowance (5 kg)', 237.00, true),
    ('d0000000-0000-0000-0000-000000000002', 'Terminal Fees', 273.00, true),
    ('d0000000-0000-0000-0000-000000000003', 'Travel Insurance', 208.00, true);
