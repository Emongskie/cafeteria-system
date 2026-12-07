package ph.kapengbarako.repository;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ph.kapengbarako.entity.OrderItem;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
    @Query(value = """
        SELECT oi.product_id AS productId,
               COALESCE(p.name, MAX(oi.product_name)) AS productName,
               SUM(oi.quantity) AS quantity
        FROM order_items oi
        JOIN shop_orders o ON o.id = oi.order_id
        JOIN payments pay ON pay.order_id = o.id
        LEFT JOIN products p ON p.id = oi.product_id
        WHERE o.status = 'COMPLETED' AND o.payment_status = 'PAID'
          AND pay.status = 'PAID' AND pay.demo_payment = false
          AND o.created_at >= :fromDate AND o.created_at < :toDate
        GROUP BY oi.product_id, p.name
        ORDER BY SUM(oi.quantity) DESC, COALESCE(p.name, MAX(oi.product_name)) ASC
        LIMIT 1
        """, nativeQuery = true)
    Optional<BestSellerProjection> findBestSeller(@Param("fromDate") Instant fromDate, @Param("toDate") Instant toDate);
}
