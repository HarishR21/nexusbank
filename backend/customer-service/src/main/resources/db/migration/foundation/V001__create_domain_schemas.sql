CREATE SCHEMA customer;
CREATE SCHEMA onboarding;
CREATE SCHEMA service;
CREATE SCHEMA audit;
CREATE SCHEMA integration;

-- Grant table privileges explicitly in the migration that creates each table.
GRANT USAGE ON SCHEMA customer, onboarding, service, audit, integration TO customer_user;
