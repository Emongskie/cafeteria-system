package ph.kapengbarako.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ph.kapengbarako.dto.ApiDtos.ProductInput;
import ph.kapengbarako.entity.Product;
import ph.kapengbarako.repository.ActivityLogRepository;
import ph.kapengbarako.repository.ProductRepository;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {
    @Mock ProductRepository products;
    @Mock ActivityLogRepository activity;
    private ProductService service;

    @BeforeEach void setUp() {
        service = new ProductService(products, activity, Clock.fixed(Instant.parse("2026-12-05T04:00:00Z"), ZoneId.of("Asia/Manila")));
    }

    @Test void createsProductFromOwnerInput() {
        when(products.save(any())).thenAnswer(call -> call.getArgument(0));
        var result = service.create(new ProductInput("Iced Barako", "Coffee", "Cold brewed", new BigDecimal("99.00"), null, true, 12, java.util.List.of("Small","Medium","Large"), java.util.Map.of("Small", new BigDecimal("89.00"), "Medium", new BigDecimal("109.00"), "Large", new BigDecimal("129.00"))));
        assertEquals("Iced Barako", result.name());
        assertEquals(new BigDecimal("99.00"), result.price());
        assertEquals(12, result.stockQuantity());
        assertEquals(java.util.List.of("Small","Medium","Large"), result.sizes());
        assertEquals(new BigDecimal("109.00"), result.sizePrices().get("Medium"));
    }

    @Test void savesConfiguredReorderLevel() {
        when(products.save(any())).thenAnswer(call -> call.getArgument(0));
        var result = service.create(new ProductInput("Low Stock Latte", "Coffee", "", new BigDecimal("100.00"),
            null, true, 3, java.util.List.of("Small","Medium","Large"), java.util.Map.of(), 3));
        assertEquals(3, result.reorderLevel());
    }

    @Test void updatesPriceAndAvailability() {
        Product product = new Product("Iced Barako", "Coffee", "Old", new BigDecimal("90.00"), null, true, 4);
        when(products.findById(1L)).thenReturn(Optional.of(product));
        var result = service.update(1L, new ProductInput("Iced Barako", "Coffee", "New recipe", new BigDecimal("105.00"), null, false, 0, java.util.List.of("Regular"), java.util.Map.of()));
        assertEquals(new BigDecimal("105.00"), result.price());
        assertEquals("New recipe", result.description());
        assertEquals(false, result.available());
        assertEquals(0, result.stockQuantity());
    }

    @Test void removesProductFromCurrentMenu() {
        Product product = new Product("Seasonal Latte", "Coffee", "Limited", new BigDecimal("120.00"), null, true, null);
        when(products.findById(1L)).thenReturn(Optional.of(product));
        service.delete(1L);
        verify(products).delete(product);
    }
}
