-- Committing a branch change also changes the cache namespace. A reader that
-- finishes late can populate only the previous namespace, which expires by TTL.
CREATE TABLE organization.directory_revision (
    singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton),
    revision uuid NOT NULL DEFAULT gen_random_uuid()
);
INSERT INTO organization.directory_revision DEFAULT VALUES;
CREATE FUNCTION organization.refresh_directory_revision() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog AS $$
BEGIN
    UPDATE organization.directory_revision SET revision=gen_random_uuid();
    RETURN NULL;
END;
$$;
CREATE TRIGGER refresh_directory AFTER INSERT OR UPDATE ON organization.branches
FOR EACH STATEMENT EXECUTE FUNCTION organization.refresh_directory_revision();
GRANT SELECT ON organization.directory_revision TO core_user;
