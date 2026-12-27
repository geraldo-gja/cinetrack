-- Only the database entrypoint runs this file, once per new data volume.
DO $$
BEGIN
    IF current_database() NOT IN ('cinetrack_demo', 'cinetrack_real') THEN
        RAISE EXCEPTION 'CINETRACK_MODE must be demo or real';
    END IF;
END
$$;

SELECT gen_random_uuid() AS app_password \gset
CREATE ROLE cinetrack LOGIN PASSWORD :'app_password';
GRANT CREATE ON SCHEMA public TO cinetrack;

-- Spring reads this file from a read-only configuration tree.
\o /run/cinetrack/spring.datasource.password
\qecho :app_password
\o
