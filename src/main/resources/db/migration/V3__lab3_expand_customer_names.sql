ALTER TABLE customers
    ADD COLUMN first_name VARCHAR(255),
    ADD COLUMN last_name VARCHAR(255);

CREATE FUNCTION split_customer_name(customer_name TEXT)
RETURNS TABLE (first_name TEXT, last_name TEXT)
LANGUAGE SQL IMMUTABLE STRICT AS $$
    SELECT COALESCE(parts[1], customer_name), COALESCE(parts[2], '')
    FROM (SELECT regexp_match(customer_name, '^([^ ]+) (.+)$') AS parts) AS parsed;
$$;

CREATE FUNCTION sync_customer_names() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.first_name IS NULL
        OR (TG_OP = 'UPDATE' AND NEW.full_name IS DISTINCT FROM OLD.full_name) THEN
        SELECT first_name, last_name INTO NEW.first_name, NEW.last_name
        FROM split_customer_name(NEW.full_name);
    ELSE
        NEW.full_name := concat_ws(' ', NEW.first_name, NULLIF(NEW.last_name, ''));
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER customers_sync_names
BEFORE INSERT OR UPDATE OF full_name, first_name, last_name ON customers
FOR EACH ROW EXECUTE FUNCTION sync_customer_names();
