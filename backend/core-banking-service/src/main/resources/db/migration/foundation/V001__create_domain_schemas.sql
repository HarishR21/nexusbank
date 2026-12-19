CREATE SCHEMA organization;
CREATE SCHEMA banking;
CREATE SCHEMA finance;
CREATE SCHEMA payments;
CREATE SCHEMA risk;
CREATE SCHEMA workflow;
CREATE SCHEMA reporting;
CREATE SCHEMA audit;
CREATE SCHEMA integration;

-- Grant table privileges explicitly in the migration that creates each table.
GRANT USAGE ON SCHEMA organization, banking, finance, payments, risk, workflow, reporting, audit, integration TO core_user;
