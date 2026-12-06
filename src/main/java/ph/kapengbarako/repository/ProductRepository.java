package ph.kapengbarako.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import ph.kapengbarako.entity.Product;

public interface ProductRepository extends JpaRepository<Product, Long> {
    List<Product> findByAvailableTrueOrderByCategoryAscNameAsc();
    List<Product> findAllByOrderByCategoryAscNameAsc();
    boolean existsByImageUrlAndAvailableTrue(String imageUrl);
}
