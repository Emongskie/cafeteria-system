package ph.kapengbarako.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import ph.kapengbarako.entity.ShopOrder;

public interface OrderRepository extends JpaRepository<ShopOrder, Long> {
    List<ShopOrder> findTop20ByOrderByCreatedAtDesc();
    List<ShopOrder> findByCreatedAtAfterOrderByCreatedAtDesc(Instant from);
    List<ShopOrder> findByCreatedAtBetweenOrderByCreatedAtAsc(Instant from, Instant to);
    List<ShopOrder> findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAsc(Instant from, Instant to);
    Optional<ShopOrder> findByOrderNumber(String orderNumber);
    List<ShopOrder> findAllByOrderByCreatedAtDesc();
}
