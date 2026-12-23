-- FOR SHARE needs update privilege on at least one column per locked relation.
-- Keep identity links and banking status read-only for the portal runtime.
ALTER TABLE customer.customer_identities ADD COLUMN version bigint NOT NULL DEFAULT 0;
ALTER TABLE customer.customers ADD COLUMN version bigint NOT NULL DEFAULT 0;
GRANT UPDATE(version) ON customer.customer_identities, customer.customers TO customer_user;
