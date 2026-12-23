package com.rbdip.bookstore.order;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface CustomerRepository extends JpaRepository<Customer, Long> {

    @Query(value = """
            INSERT INTO customers (full_name, address, phone)
            VALUES (:fullName, :address, :phone)
            ON CONFLICT ON CONSTRAINT customers_contact_key
            DO UPDATE SET full_name = EXCLUDED.full_name
            RETURNING *
            """, nativeQuery = true)
    Customer findOrCreate(String fullName, String address, String phone);
}
