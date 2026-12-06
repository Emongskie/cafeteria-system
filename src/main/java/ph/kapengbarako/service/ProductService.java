package ph.kapengbarako.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ph.kapengbarako.dto.ApiDtos.ProductDto;
import ph.kapengbarako.dto.ApiDtos.ProductInput;
import ph.kapengbarako.entity.ActivityLog;
import ph.kapengbarako.entity.Product;
import ph.kapengbarako.repository.ActivityLogRepository;
import ph.kapengbarako.repository.ProductRepository;

@Service
public class ProductService {
    private final ProductRepository products;
    private final ActivityLogRepository activity;
    private final Clock clock;

    public ProductService(ProductRepository products, ActivityLogRepository activity, Clock clock) {
        this.products = products; this.activity = activity; this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ProductDto> list(boolean includeUnavailable) {
        return (includeUnavailable ? products.findAllByOrderByCategoryAscNameAsc() : products.findByAvailableTrueOrderByCategoryAscNameAsc())
            .stream().map(ProductService::dto).toList();
    }

    @Transactional
    public ProductDto create(ProductInput input) {
        validateStock(input.stockQuantity());
        Product product = products.save(new Product(input.name().trim(), input.category().trim(), input.description(), input.price(), input.imageUrl(), input.available(), input.stockQuantity()));
        product.setSizes(input.sizes());
        activity.save(new ActivityLog("Added product: " + product.getName(), Instant.now(clock)));
        return dto(product);
    }

    @Transactional
    public ProductDto update(long id, ProductInput input) {
        validateStock(input.stockQuantity());
        Product product = getEntity(id);
        product.update(input.name().trim(), input.category().trim(), input.description(), input.price(), input.imageUrl(), input.available(), input.stockQuantity());
        product.setSizes(input.sizes());
        activity.save(new ActivityLog("Updated product: " + product.getName(), Instant.now(clock)));
        return dto(product);
    }

    @Transactional
    public void delete(long id) {
        Product product = getEntity(id);
        String name = product.getName();
        products.delete(product);
        activity.save(new ActivityLog("Deleted product: " + name, Instant.now(clock)));
    }

    public Product getEntity(long id) {
        return products.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
    }

    @Transactional
    public ProductDto updateImage(long id, String url) {
        Product product = getEntity(id); product.setImageUrl(url);
        activity.save(new ActivityLog("Changed photo for: " + product.getName(), Instant.now(clock)));
        return dto(product);
    }

    private void validateStock(Integer quantity) {
        if (quantity != null && quantity < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Stock cannot be negative");
    }
    public static ProductDto dto(Product p) {
        return new ProductDto(p.getId(), p.getName(), p.getCategory(), p.getDescription(), p.getPrice(), p.getImageUrl(), p.isAvailable(), p.getStockQuantity(), p.getSizes(), p.getUpdatedAt());
    }
}
