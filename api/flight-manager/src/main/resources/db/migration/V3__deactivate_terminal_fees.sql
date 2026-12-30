-- Terminal fees were removed from the optional add-on catalog.
-- Deactivate instead of deleting so existing bookings keep their add-on row.
UPDATE additional_item
SET is_active = false
WHERE id = 'd0000000-0000-0000-0000-000000000002';
