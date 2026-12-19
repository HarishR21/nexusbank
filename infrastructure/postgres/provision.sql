-- Run as the cluster administrator. CREATE DATABASE requires autocommit.
SELECT pg_advisory_lock(140015);
\getenv core_user CORE_USER_PASSWORD
\getenv core_migrator CORE_MIGRATOR_PASSWORD
\getenv customer_user CUSTOMER_USER_PASSWORD
\getenv customer_migrator CUSTOMER_MIGRATOR_PASSWORD
\getenv notification_user NOTIFICATION_USER_PASSWORD
\getenv notification_migrator NOTIFICATION_MIGRATOR_PASSWORD
\getenv payment_user PAYMENT_USER_PASSWORD
\getenv payment_migrator PAYMENT_MIGRATOR_PASSWORD
\getenv keycloak_user KEYCLOAK_USER_PASSWORD

CREATE TEMP TABLE accounts (role_name text PRIMARY KEY, secret text NOT NULL CHECK (secret <> ''));
INSERT INTO accounts VALUES
    ('core_user', :'core_user'),
    ('core_migrator', :'core_migrator'),
    ('customer_user', :'customer_user'),
    ('customer_migrator', :'customer_migrator'),
    ('notification_user', :'notification_user'),
    ('notification_migrator', :'notification_migrator'),
    ('payment_user', :'payment_user'),
    ('payment_migrator', :'payment_migrator'),
    ('keycloak_user', :'keycloak_user');

-- Never repurpose an existing administrator or a role with inherited access.
DO $$
BEGIN
    IF EXISTS (
        SELECT FROM accounts a JOIN pg_roles r ON r.rolname = a.role_name
        WHERE r.rolsuper OR r.rolcreatedb OR r.rolcreaterole OR r.rolreplication
            OR r.rolbypassrls OR EXISTS (SELECT FROM pg_auth_members WHERE member = r.oid)
    ) THEN
        RAISE EXCEPTION 'Reserved service role already has elevated privileges';
    END IF;
END $$;

SELECT format('CREATE ROLE %I LOGIN', role_name)
FROM accounts WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = role_name)
\gexec
SELECT format('ALTER ROLE %I LOGIN PASSWORD %L', role_name, secret) FROM accounts
\gexec
DROP TABLE accounts;

CREATE TEMP TABLE services (db text, runtime text, migrator text);
INSERT INTO services VALUES
    ('nexusbank_core', 'core_user', 'core_migrator'),
    ('nexusbank_customer', 'customer_user', 'customer_migrator'),
    ('nexusbank_notification', 'notification_user', 'notification_migrator'),
    ('nexusbank_payment', 'payment_user', 'payment_migrator'),
    ('nexusbank_keycloak', 'keycloak_user', NULL);

SELECT format('CREATE DATABASE %I OWNER %I', db, coalesce(migrator, runtime))
FROM services WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = db)
\gexec
DO $$
BEGIN
    IF EXISTS (
        SELECT FROM services s JOIN pg_database d ON d.datname = s.db
        WHERE pg_get_userbyid(d.datdba) <> coalesce(s.migrator, s.runtime)
    ) THEN
        RAISE EXCEPTION 'Unexpected existing database owner. Inspect before proceeding.';
    END IF;
END $$;

SELECT format('REVOKE ALL ON DATABASE %I FROM PUBLIC', db) FROM services
\gexec
SELECT format('GRANT CONNECT ON DATABASE %I TO %I', db, runtime) FROM services
\gexec

-- The application role never owns Flyway metadata.
\connect nexusbank_core
CREATE SCHEMA IF NOT EXISTS migration AUTHORIZATION core_migrator;
\connect nexusbank_customer
CREATE SCHEMA IF NOT EXISTS migration AUTHORIZATION customer_migrator;
\connect nexusbank_notification
CREATE SCHEMA IF NOT EXISTS migration AUTHORIZATION notification_migrator;
\connect nexusbank_payment
CREATE SCHEMA IF NOT EXISTS migration AUTHORIZATION payment_migrator;
