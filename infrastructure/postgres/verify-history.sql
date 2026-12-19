DO $$
DECLARE
    service text := replace(current_database(), 'nexusbank_', '');
    runtime text := service || '_user';
BEGIN
    IF (SELECT count(*) FROM migration.flyway_schema_history
        WHERE version IN ('1', '001') AND success AND installed_by = service || '_migrator') <> 1 THEN
        RAISE EXCEPTION 'Missing initial migration for %', service;
    END IF;
    IF has_database_privilege(runtime, current_database(), 'CREATE')
        OR has_table_privilege(runtime, 'migration.flyway_schema_history', 'INSERT,UPDATE,DELETE,TRUNCATE')
        OR EXISTS (SELECT FROM pg_namespace WHERE nspname !~ '^pg_' AND
            has_schema_privilege(runtime, oid, 'CREATE')) THEN
        RAISE EXCEPTION 'Excess runtime privileges for %', service;
    END IF;
END $$;
