package ph.kapengbarako.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;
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
        validateSizes(input.category(), input.sizePrices());
        Product product = products.save(new Product(input.name().trim(), input.category().trim(), input.description(), input.price(), input.imageUrl(), input.available(), input.stockQuantity()));
        product.setReorderLevel(input.reorderLevel() == null ? 5 : input.reorderLevel());
        product.setSizes(configuredSizes(input.category()));
        product.setSizePrices(isSizedDrink(input.category()) ? input.sizePrices() : Map.of());
        activity.save(new ActivityLog("Added product: " + product.getName(), Instant.now(clock)));
        return dto(product);
    }

    @Transactional
    public ProductDto update(long id, ProductInput input) {
        validateStock(input.stockQuantity());
        validateSizes(input.category(), input.sizePrices());
        Product product = getEntity(id);
        product.update(input.name().trim(), input.category().trim(), input.description(), input.price(), input.imageUrl(), input.available(), input.stockQuantity());
        if (input.reorderLevel() != null) product.setReorderLevel(input.reorderLevel());
        product.setSizes(configuredSizes(input.category()));
        product.setSizePrices(isSizedDrink(input.category()) ? input.sizePrices() : Map.of());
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
    private void validateSizes(String category, Map<String, BigDecimal> prices) {
        if (prices == null) return;
        List<String> allowed = configuredSizes(category);
        if (!allowed.containsAll(prices.keySet())) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST, "Each size price must match a configured product size");
        if (prices.values().stream().anyMatch(price -> price == null || price.compareTo(BigDecimal.ZERO) <= 0)) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST, "Size prices must be greater than zero");
    }
    private List<String> configuredSizes(String category) { return isSizedDrink(category) ? List.of("Small", "Medium", "Large") : List.of("Regular"); }
    private boolean isSizedDrink(String category) { return category != null && (category.equalsIgnoreCase("Coffee") || category.equalsIgnoreCase("Tea")); }
    public static ProductDto dto(Product p) {
        Map<String, BigDecimal> prices = p.getSizePrices().entrySet().stream().filter(entry -> p.getSizes().contains(entry.getKey())).collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (first, second) -> first, java.util.LinkedHashMap::new));
        return new ProductDto(p.getId(), p.getName(), p.getCategory(), p.getDescription(), p.getPrice(), p.getImageUrl(), p.isAvailable(), p.getStockQuantity(), p.getSizes(), prices, p.getUpdatedAt(), p.getReorderLevel());
    }
}
