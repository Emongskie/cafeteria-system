package ph.kapengbarako.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import ph.kapengbarako.entity.SupplyItem;

public interface SupplyRepository extends JpaRepository<SupplyItem, Long> {
    List<SupplyItem> findAllByOrderByNameAsc();
}
