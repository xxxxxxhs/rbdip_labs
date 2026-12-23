UPDATE customers c
SET (first_name, last_name) = (
    SELECT first_name, last_name FROM split_customer_name(c.full_name)
)
WHERE c.first_name IS NULL OR c.last_name IS NULL;

ALTER TABLE customers
    ALTER COLUMN first_name SET NOT NULL,
    ALTER COLUMN last_name SET NOT NULL,
    ADD CONSTRAINT customers_name_contact_key
        UNIQUE NULLS NOT DISTINCT (first_name, last_name, address, phone);
