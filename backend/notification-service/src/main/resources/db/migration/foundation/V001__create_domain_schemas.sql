CREATE SCHEMA notification;
CREATE SCHEMA integration;

-- Grant table privileges explicitly in the migration that creates each table.
GRANT USAGE ON SCHEMA notification, integration TO notification_user;
