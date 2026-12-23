package com.rbdip.bookstore.order;

import com.rbdip.bookstore.purchase.PurchaseLookup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long>, PurchaseLookup {

    // Намеренно нет @EntityGraph/JOIN FETCH-варианта - используется в цикле
    // контроллером, что и создаёт N+1 (см. OrderController#listOrders).
    @Override
    @Query(value = """
            SELECT EXISTS (
                SELECT 1
                FROM order_items i
                JOIN orders o ON o.id = i.order_id
                JOIN customers c ON c.id = o.customer_id
                JOIN split_customer_name(:customerName) n
                    ON n.first_name = c.first_name AND n.last_name = c.last_name
                WHERE i.product_id = :productId
            )
            """, nativeQuery = true)
    boolean hasPurchased(Long productId, String customerName);
}
