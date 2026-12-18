CREATE SCHEMA payment;
CREATE SCHEMA simulation;

-- Grant table privileges explicitly in the migration that creates each table.
GRANT USAGE ON SCHEMA payment, simulation TO payment_user;
