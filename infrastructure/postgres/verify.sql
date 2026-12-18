-- Exercise every role against every service database after a restart.
DO $$
DECLARE
    svc text;
    target text;
    account text;
BEGIN
    FOREACH svc IN ARRAY ARRAY['core','customer','notification','payment','keycloak'] LOOP
        FOREACH account IN ARRAY ARRAY[svc || '_user', svc || '_migrator'] LOOP
            CONTINUE WHEN account = 'keycloak_migrator';
            FOREACH target IN ARRAY ARRAY['core','customer','notification','payment','keycloak'] LOOP
                IF has_database_privilege(account, 'nexusbank_' || target, 'CONNECT') <> (svc = target) THEN
                    RAISE EXCEPTION 'Incorrect CONNECT permission for % on %', account, target;
                END IF;
            END LOOP;
        END LOOP;
    END LOOP;
    IF NOT has_database_privilege('keycloak_user','nexusbank_keycloak','CREATE') THEN
        RAISE EXCEPTION 'Keycloak cannot manage its own schemas';
    END IF;
END $$;

\connect nexusbank_core
\ir verify-history.sql
\connect nexusbank_customer
\ir verify-history.sql
\connect nexusbank_notification
\ir verify-history.sql
\connect nexusbank_payment
\ir verify-history.sql
