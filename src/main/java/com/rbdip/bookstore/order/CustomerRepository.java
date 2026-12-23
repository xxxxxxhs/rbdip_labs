package com.rbdip.bookstore.order;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface CustomerRepository extends JpaRepository<Customer, Long> {

    @Query(value = """
            INSERT INTO customers (first_name, last_name, address, phone)
            SELECT first_name, last_name, :address, :phone
            FROM split_customer_name(:fullName)
            ON CONFLICT ON CONSTRAINT customers_name_contact_key
            DO UPDATE SET first_name = EXCLUDED.first_name
            RETURNING id, first_name, last_name, address, phone
            """, nativeQuery = true)
    Customer findOrCreate(String fullName, String address, String phone);
}
