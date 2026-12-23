DROP TRIGGER customers_sync_names ON customers;
DROP FUNCTION sync_customer_names();

ALTER TABLE customers
    DROP CONSTRAINT customers_contact_key,
    DROP COLUMN full_name;
